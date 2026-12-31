/**
 * SkyADB USB fd 引导库（LD_PRELOAD）。
 *
 * 在 adb/fastboot 进程启动阶段（main 之前）连接应用内的 UsbFdBroker Unix 域套接字，
 * 通过 SCM_RIGHTS 接收应用经 UsbManager 打开的 USB 设备 fd，并写入 TERMUX_USB_FD。
 * Termux 版 android-tools 的 libusb 适配层会读取该环境变量，把已有 fd 直接包装为
 * libusb 设备，因此无需访问 /dev/bus/usb，也不需要 root。
 *
 * adb client 启动 adb server 时会 fork+exec 自身：fd 保持无 FD_CLOEXEC，环境变量随之
 * 继承，server 进程检测到 fd 仍然有效后直接复用，不再重复连接 broker。
 */
#define _GNU_SOURCE

#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>

static int connect_broker(const char *socket_path) {
    int sock = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (sock < 0) {
        return -1;
    }
    int last_errno = EINVAL;
    size_t length = strlen(socket_path);
    struct sockaddr_un addr;

    // 1) 文件系统命名空间：sun_path 为以 NUL 结尾的路径（应用私有目录下的套接字）。
    if (length < sizeof(addr.sun_path)) {
        memset(&addr, 0, sizeof(addr));
        addr.sun_family = AF_UNIX;
        memcpy(addr.sun_path, socket_path, length + 1);
        socklen_t addr_len =
            (socklen_t) (offsetof(struct sockaddr_un, sun_path) + length + 1);
        if (connect(sock, (struct sockaddr *) &addr, addr_len) == 0) {
            return sock;
        }
        last_errno = errno;
    }

    // 2) Android 抽象命名空间（LocalServerSocket(String) 使用）：sun_path[0] 为 NUL。
    if (length + 1 < sizeof(addr.sun_path)) {
        memset(&addr, 0, sizeof(addr));
        addr.sun_family = AF_UNIX;
        memcpy(addr.sun_path + 1, socket_path, length);
        socklen_t addr_len =
            (socklen_t) (offsetof(struct sockaddr_un, sun_path) + 1 + length);
        if (connect(sock, (struct sockaddr *) &addr, addr_len) == 0) {
            return sock;
        }
        last_errno = errno;
    }

    close(sock);
    errno = last_errno;
    return -1;
}

static int receive_usb_fd(const char *socket_path) {
    int sock = connect_broker(socket_path);
    if (sock < 0) {
        return -1;
    }

    char dummy = 0;
    struct iovec iov;
    memset(&iov, 0, sizeof(iov));
    iov.iov_base = &dummy;
    iov.iov_len = 1;

    union {
        struct cmsghdr align;
        char buffer[CMSG_SPACE(sizeof(int))];
    } control;
    memset(&control, 0, sizeof(control));

    struct msghdr message;
    memset(&message, 0, sizeof(message));
    message.msg_iov = &iov;
    message.msg_iovlen = 1;
    message.msg_control = control.buffer;
    message.msg_controllen = sizeof(control.buffer);

    ssize_t received;
    do {
        received = recvmsg(sock, &message, 0);
    } while (received < 0 && errno == EINTR);

    int fd = -1;
    if (received > 0) {
        struct cmsghdr *header = CMSG_FIRSTHDR(&message);
        for (; header != NULL; header = CMSG_NXTHDR(&message, header)) {
            if (header->cmsg_level == SOL_SOCKET && header->cmsg_type == SCM_RIGHTS &&
                header->cmsg_len >= CMSG_LEN(sizeof(int))) {
                memcpy(&fd, CMSG_DATA(header), sizeof(int));
                break;
            }
        }
    } else if (received < 0) {
        int recv_errno = errno;
        close(sock);
        errno = recv_errno;
        return -1;
    }
    close(sock);
    if (fd < 0) {
        errno = received == 0 ? ECONNRESET : ENODEV;
        return -1;
    }

    // 确保 fd 在后续 exec（adb client 启动 adb server）后仍然有效。
    int flags = fcntl(fd, F_GETFD);
    if (flags >= 0) {
        fcntl(fd, F_SETFD, flags & ~FD_CLOEXEC);
    }
    return fd;
}

__attribute__((constructor))
static void skyadb_usb_fd_bootstrap(void) {
    const char *existing = getenv("TERMUX_USB_FD");
    if (existing != NULL && *existing != '\0') {
        // 继承自父 adb 进程的 fd 仍然有效时（例如 adb server 子进程）直接复用。
        char *end = NULL;
        long value = strtol(existing, &end, 10);
        if (end != existing && *end == '\0' && value >= 0 && fcntl((int) value, F_GETFD) != -1) {
            return;
        }
        unsetenv("TERMUX_USB_FD");
    }

    const char *socket_path = getenv("SKYADB_USB_FD_SOCKET");
    if (socket_path == NULL || *socket_path == '\0') {
        return;
    }
    int fd = receive_usb_fd(socket_path);
    if (fd < 0) {
        dprintf(STDERR_FILENO, "skyadb-usb-shim: failed to receive USB fd from broker: %s\n",
                strerror(errno));
        return;
    }
    char value[16];
    snprintf(value, sizeof(value), "%d", fd);
    setenv("TERMUX_USB_FD", value, 1);
}

/**
 * 应用进程内通过 JNI 直接发送 USB fd：
 * 对 LocalSocket 的 fd 调用 sendmsg(SCM_RIGHTS)，避免 Java 侧反射隐藏 API。
 * 对应 Kotlin UsbFdBroker.trySendFdNative(FileDescriptor, Int)。
 */
JNIEXPORT jboolean JNICALL
Java_com_CutePZY_SkyADB_adb_UsbFdBroker_trySendFdNative(
        JNIEnv *env, jobject instance, jobject socket_fd_object, jint usb_fd) {
    (void) instance;
    if (socket_fd_object == NULL || usb_fd < 0) {
        return JNI_FALSE;
    }
    jclass fd_class = (*env)->GetObjectClass(env, socket_fd_object);
    if (fd_class == NULL) {
        return JNI_FALSE;
    }
    jfieldID descriptor_field = (*env)->GetFieldID(env, fd_class, "descriptor", "I");
    if (descriptor_field == NULL) {
        (*env)->ExceptionClear(env);
        return JNI_FALSE;
    }
    int socket_fd = (*env)->GetIntField(env, socket_fd_object, descriptor_field);
    if (socket_fd < 0) {
        return JNI_FALSE;
    }

    char payload = 1;
    struct iovec iov;
    memset(&iov, 0, sizeof(iov));
    iov.iov_base = &payload;
    iov.iov_len = 1;

    union {
        struct cmsghdr align;
        char buffer[CMSG_SPACE(sizeof(int))];
    } control;
    memset(&control, 0, sizeof(control));

    struct msghdr message;
    memset(&message, 0, sizeof(message));
    message.msg_iov = &iov;
    message.msg_iovlen = 1;
    message.msg_control = control.buffer;
    message.msg_controllen = sizeof(control.buffer);

    struct cmsghdr *header = CMSG_FIRSTHDR(&message);
    if (header == NULL) {
        return JNI_FALSE;
    }
    header->cmsg_level = SOL_SOCKET;
    header->cmsg_type = SCM_RIGHTS;
    header->cmsg_len = CMSG_LEN(sizeof(int));
    int usb_fd_value = (int) usb_fd;
    memcpy(CMSG_DATA(header), &usb_fd_value, sizeof(int));
    message.msg_controllen = CMSG_SPACE(sizeof(int));

    ssize_t sent;
    do {
        sent = sendmsg(socket_fd, &message, MSG_NOSIGNAL);
    } while (sent < 0 && errno == EINTR);
    return sent == 1 ? JNI_TRUE : JNI_FALSE;
}
