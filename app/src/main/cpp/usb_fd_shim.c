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
    size_t length = strlen(socket_path);
    struct sockaddr_un addr;

    // 1) 文件系统命名空间：sun_path 为以 NUL 结尾的路径。
    if (length < sizeof(addr.sun_path)) {
        memset(&addr, 0, sizeof(addr));
        addr.sun_family = AF_UNIX;
        memcpy(addr.sun_path, socket_path, length + 1);
        if (connect(sock, (struct sockaddr *) &addr, sizeof(addr)) == 0) {
            return sock;
        }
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
    }

    close(sock);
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
    }
    close(sock);
    if (fd < 0) {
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
        return;
    }
    char value[16];
    snprintf(value, sizeof(value), "%d", fd);
    setenv("TERMUX_USB_FD", value, 1);
}
