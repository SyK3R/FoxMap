#include <stdlib.h>
#include <fcntl.h>
#include <linux/input.h>
#include <linux/uinput.h>
#include <poll.h>
#include <signal.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>

#define HAS(bits, n) (bits[(n) / 8] & (1 << ((n) % 8)))
#define MAX_MICE 8
#define VIRTUAL_NAME "FoxMap Mouse"

static int virtual_fd = -1;

static void forward(const struct input_event *e) {
    if (write(virtual_fd, e, sizeof *e) != sizeof *e) exit(4);
}

/* Mouse virtual: mantém o cursor normal do Android funcionando. */
static int create_virtual(void) {
    int fd = open("/dev/uinput", O_WRONLY);
    if (fd < 0) return -1;
    ioctl(fd, UI_SET_EVBIT, EV_KEY);
    ioctl(fd, UI_SET_EVBIT, EV_REL);
    for (int b = BTN_LEFT; b <= BTN_TASK; b++) ioctl(fd, UI_SET_KEYBIT, b);
    int axes[] = {REL_X, REL_Y, REL_WHEEL, REL_HWHEEL, 0x0b, 0x0c}; /* 0x0b/0x0c: rolagem fina */
    for (int i = 0; i < 6; i++) ioctl(fd, UI_SET_RELBIT, axes[i]);
    struct uinput_setup setup;
    memset(&setup, 0, sizeof setup);
    setup.id.bustype = BUS_VIRTUAL;
    strcpy(setup.name, VIRTUAL_NAME);
    if (ioctl(fd, UI_DEV_SETUP, &setup) < 0 || ioctl(fd, UI_DEV_CREATE) < 0) return -1;
    return fd;
}

/* Abre e prende todos os mouses: um só aparelho pode criar vários dispositivos. */
static int grab_mice(struct pollfd *mice, int *found) {
    char path[32];
    int count = 0;
    for (int i = 0; i < 64 && count < MAX_MICE; i++) {
        snprintf(path, sizeof path, "/dev/input/event%d", i);
        int fd = open(path, O_RDONLY);
        if (fd < 0) continue;
        char name[64] = {0};
        ioctl(fd, EVIOCGNAME(sizeof name - 1), name);
        unsigned char rel[REL_MAX / 8 + 1] = {0};
        unsigned char key[KEY_MAX / 8 + 1] = {0};
        ioctl(fd, EVIOCGBIT(EV_REL, sizeof rel), rel);
        ioctl(fd, EVIOCGBIT(EV_KEY, sizeof key), key);
        if (strcmp(name, VIRTUAL_NAME) && HAS(rel, REL_X) && HAS(key, BTN_LEFT)) {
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

/* Botão direito segurado: os eventos vão para o app. No resto do tempo, para o cursor normal. */
int main(void) {
    signal(SIGPIPE, SIG_IGN);
    virtual_fd = create_virtual();
    if (virtual_fd < 0) return 2;
    struct pollfd p[MAX_MICE + 1] = {{0, POLLIN, 0}};
    int found = 0;
    int count = grab_mice(p + 1, &found);
    if (!count) return found ? 3 : 1;
    printf("G %d 0\n", count);
    fflush(stdout);

    int dx = 0, dy = 0, held = 0, left = 0;
    while (poll(p, count + 1, -1) > 0) {
        if (p[0].revents) { /* o app fechou a entrada: encerra */
            char c;
            if (read(0, &c, 1) != 1) break;
        }
        for (int i = 1; i <= count; i++) {
            if (!p[i].revents) continue;
            struct input_event e;
            if (read(p[i].fd, &e, sizeof e) != sizeof e) {
                p[i].fd = -1; /* desconectado */
                continue;
            }
            if (e.type == EV_KEY && e.code == BTN_RIGHT) {
                if (e.value < 2) {
                    held = e.value;
                    dx = dy = 0;
                    printf("R %d 0\n", held);
                }
            } else if (held && e.type == EV_REL) {
                if (e.code == REL_X) dx += e.value;
                if (e.code == REL_Y) dy += e.value;
                if (e.code == REL_WHEEL) printf("W %d 0\n", e.value);
            } else if (e.type == EV_KEY && e.code == BTN_LEFT && (left || (held && e.value == 1))) {
                /* clique iniciado com o direito segurado: vai pelo app até soltar */
                if (e.value < 2) {
                    left = e.value;
                    printf("L %d 0\n", left);
                }
            } else if (held && e.type == EV_SYN) {
                if (dx || dy) printf("M %d %d\n", dx, dy);
                dx = dy = 0;
                forward(&e); /* entrega o que já tinha ido para o mouse virtual */
            } else if (e.type == EV_KEY || e.type == EV_REL || e.type == EV_SYN) {
                forward(&e);
            }
        }
        if (fflush(stdout) != 0) break;
    }
    return 0; /* ao sair, o sistema solta os mouses e apaga o virtual */
}
