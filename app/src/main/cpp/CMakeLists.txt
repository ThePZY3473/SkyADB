cmake_minimum_required(VERSION 3.22.1)
project(skyadb_usb_shim C)

# 以 libskyadb_usb_shim.so 形式随 APK 安装到 nativeLibraryDir，
# 运行时由 OriginalTools 通过 LD_PRELOAD 加载。
add_library(skyadb_usb_shim SHARED usb_fd_shim.c)
target_compile_options(skyadb_usb_shim PRIVATE -Wall -Wextra -O2)
target_link_options(skyadb_usb_shim PRIVATE -Wl,-z,noexecstack)
