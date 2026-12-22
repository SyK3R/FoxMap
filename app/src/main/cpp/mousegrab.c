#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <signal.h>
#include <stdio.h>
#include <sys/ioctl.h>
#include <unistd.h>

#define HAS(bits, n) (bits[(n) / 8] & (1 << ((n) % 8)))

static int find_mouse(void) {
    char path[32];
    for (int i = 0; i < 64; i++) {
        snprintf(path, sizeof path, "/dev/input/event%d", i);
        int fd = open(path, O_RDONLY);
        if (fd < 0) continue;
        unsigned char rel[REL_MAX / 8 + 1] = {0}, key[KEY_MAX / 8 + 1] = {0};
        ioctl(fd, EVIOCGBIT(EV_REL, sizeof rel), rel);
        ioctl(fd, EVIOCGBIT(EV_KEY, sizeof key), key);
        if (HAS(rel, REL_X) && HAS(key, BTN_RIGHT)) return fd;
        close(fd);
    }
    return -1;
}

/* Captura o mouse até o app fechar a entrada padrão ou o mouse sumir. */
int main(void) {
    signal(SIGPIPE, SIG_IGN);
    int fd = find_mouse();
    if (fd < 0 || ioctl(fd, EVIOCGRAB, 1) < 0) return 1;
    struct pollfd p[2] = {{fd, POLLIN, 0}, {0, POLLIN, 0}};
    int dx = 0, dy = 0;
    while (poll(p, 2, -1) > 0) {
        if (p[1].revents) break;
        struct input_event e;
        if (read(fd, &e, sizeof e) != sizeof e) break;
        if (e.type == EV_REL && e.code == REL_X) dx += e.value;
        if (e.type == EV_REL && e.code == REL_Y) dy += e.value;
        if (e.type == EV_KEY && e.code == BTN_LEFT) printf("L %d 0\n", e.value);
        if (e.type == EV_KEY && e.code == BTN_RIGHT) printf("R %d 0\n", e.value);
        if (e.type == EV_SYN && (dx || dy)) {
            printf("M %d %d\n", dx, dy);
            dx = dy = 0;
        }
        if (fflush(stdout) != 0) break;
    }
    ioctl(fd, EVIOCGRAB, 0);
    close(fd);
    return 0;
}
