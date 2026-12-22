#include <fcntl.h>
#include <linux/input.h>
#include <poll.h>
#include <signal.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>

#define HAS(bits, n) (bits[(n) / 8] & (1 << ((n) % 8)))

#define MAX_MICE 8

/* Abre e prende todos os mouses: um só aparelho pode criar vários dispositivos. */
static int grab_mice(struct pollfd *mice, int *found) {
    char path[32];
    int count = 0;
    for (int i = 0; i < 64 && count < MAX_MICE; i++) {
        snprintf(path, sizeof path, "/dev/input/event%d", i);
        int fd = open(path, O_RDONLY);
        if (fd < 0) continue;
        unsigned char rel[REL_MAX / 8 + 1] = {0};
        unsigned char key[KEY_MAX / 8 + 1] = {0};
        ioctl(fd, EVIOCGBIT(EV_REL, sizeof rel), rel);
        ioctl(fd, EVIOCGBIT(EV_KEY, sizeof key), key);
        if (HAS(rel, REL_X) && HAS(key, BTN_LEFT)) {
            (*found)++;
            if (ioctl(fd, EVIOCGRAB, 1) == 0) {
                mice[count].fd = fd;
                mice[count++].events = POLLIN;
                continue;
            }
        }
        close(fd);
    }
    return count;
}

/* Enquanto roda, o mouse é só do app: nada chega ao Android, que senão cancelaria os toques. */
int main(void) {
    signal(SIGPIPE, SIG_IGN);
    struct pollfd p[MAX_MICE + 1] = {{0, POLLIN, 0}};
    int found = 0;
    int count = grab_mice(p + 1, &found);
    if (!count) return found ? 3 : 1;
    printf("G %d 0\n", count);
    fflush(stdout);

    int dx = 0, dy = 0, moving = 0;
    for (;;) {
        int n = poll(p, count + 1, moving ? 500 : -1);
        if (n < 0) break;
        if (n == 0) { /* mouse parado: solta o dedo da câmera */
            printf("R 0 0\n");
            moving = 0;
        }
        if (p[0].revents) { /* o app fechou a entrada: encerra */
            char c;
            if (read(0, &c, 1) != 1) break;
        }
        for (int i = 1; i <= count; i++) {
            if (!p[i].revents) continue;
            struct input_event e;
            if (read(p[i].fd, &e, sizeof e) != sizeof e) {
                p[i].fd = -1; /* desconectado */
            } else if (e.type == EV_REL && e.code == REL_X) {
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
    return 0; /* ao sair, o sistema solta os mouses */
}
