#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <signal.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>

#define HAS(bits, n) (bits[(n) / 8] & (1 << ((n) % 8)))

static int find_mouse(void) {
    char path[32], name[128];
    for (int i = 0; i < 64; i++) {
        snprintf(path, sizeof path, "/dev/input/event%d", i);
        int fd = open(path, O_RDONLY);
        if (fd < 0) continue;
        unsigned char rel[REL_MAX / 8 + 1] = {0};
        unsigned char key[KEY_MAX / 8 + 1] = {0};
        memset(name, 0, sizeof name);
        ioctl(fd, EVIOCGNAME(sizeof name - 1), name);
        ioctl(fd, EVIOCGBIT(EV_REL, sizeof rel), rel);
        ioctl(fd, EVIOCGBIT(EV_KEY, sizeof key), key);
        if (HAS(rel, REL_X) && HAS(key, BTN_RIGHT)) return fd;
        close(fd);
    }
    return -1;
}

/* Enquanto roda, o mouse é só do app: nada chega ao Android, que senão cancelaria os toques. */
int main(void) {
    signal(SIGPIPE, SIG_IGN);
    int fd = find_mouse();
    if (fd < 0) return 1;
    if (ioctl(fd, EVIOCGRAB, 1) < 0) return 3;

    struct pollfd p[2] = {{fd, POLLIN, 0}, {0, POLLIN, 0}};
    int dx = 0, dy = 0, moving = 0;
    for (;;) {
        int n = poll(p, 2, moving ? 500 : -1);
        if (n < 0) break;
        if (n == 0) { /* mouse parado: solta o dedo da câmera */
            printf("R 0 0\n");
            moving = 0;
        }
        if (p[1].revents) { /* o app fechou a entrada: encerra */
            char c;
            if (read(0, &c, 1) != 1) break;
        }
        if (p[0].revents) {
            struct input_event e;
            if (read(fd, &e, sizeof e) != sizeof e) break;
            if (e.type == EV_REL && e.code == REL_X) {
                dx += e.value;
            } else if (e.type == EV_REL && e.code == REL_Y) {
                dy += e.value;
            } else if (e.type == EV_KEY && e.code == BTN_LEFT && e.value < 2) {
                printf("C %d 0\n", e.value);
            } else if (e.type == EV_SYN && (dx || dy)) {
                printf("M %d %d\n", dx, dy);
                dx = dy = 0;
                moving = 1;
            }
        }
        if (fflush(stdout) != 0) break;
    }
    ioctl(fd, EVIOCGRAB, 0);
    return 0;
}
