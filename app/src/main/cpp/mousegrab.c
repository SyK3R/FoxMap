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
#define VIRTUAL_NAME "FoxMap Mouse"

static unsigned char rel[REL_MAX / 8 + 1];

static int find_mouse(void) {
    char path[32], name[128];
    for (int i = 0; i < 64; i++) {
        snprintf(path, sizeof path, "/dev/input/event%d", i);
        int fd = open(path, O_RDONLY);
        if (fd < 0) continue;
        unsigned char key[KEY_MAX / 8 + 1] = {0};
        memset(rel, 0, sizeof rel);
        memset(name, 0, sizeof name);
        ioctl(fd, EVIOCGNAME(sizeof name - 1), name);
        ioctl(fd, EVIOCGBIT(EV_REL, sizeof rel), rel);
        ioctl(fd, EVIOCGBIT(EV_KEY, sizeof key), key);
        if (strcmp(name, VIRTUAL_NAME) && HAS(rel, REL_X) && HAS(key, BTN_RIGHT)) return fd;
        close(fd);
    }
    return -1;
}

/* Mouse virtual que repete o real, para o cursor continuar funcionando. */
static int create_virtual(void) {
    int u = open("/dev/uinput", O_WRONLY);
    if (u < 0) return -1;
    ioctl(u, UI_SET_EVBIT, EV_KEY);
    ioctl(u, UI_SET_EVBIT, EV_REL);
    for (int b = BTN_LEFT; b <= BTN_TASK; b++) ioctl(u, UI_SET_KEYBIT, b);
    for (int r = 0; r <= REL_MAX; r++)
        if (HAS(rel, r)) ioctl(u, UI_SET_RELBIT, r);
    struct uinput_setup setup = {.id = {BUS_VIRTUAL, 1, 1, 1}, .name = VIRTUAL_NAME};
    if (ioctl(u, UI_DEV_SETUP, &setup) < 0 || ioctl(u, UI_DEV_CREATE) < 0) return -1;
    return u;
}

/* Com o botão direito segurado, o movimento vai para o app e o cursor fica parado. */
int main(void) {
    signal(SIGPIPE, SIG_IGN);
    int fd = find_mouse();
    if (fd < 0) return 1;
    int out = create_virtual();
    if (out < 0) return 2;
    usleep(300000);
    if (ioctl(fd, EVIOCGRAB, 1) < 0) return 3;
    printf("G 1 0\n");
    fflush(stdout);

    struct pollfd p[2] = {{fd, POLLIN, 0}, {0, POLLIN, 0}};
    int dx = 0, dy = 0, held = 0, frozen = 0, tapping = 0;
    while (poll(p, 2, -1) > 0) {
        if (p[1].revents) { /* o app avisa: '1' há tecla segurando um toque, '0' não há */
            char c;
            if (read(0, &c, 1) != 1) break;
            frozen = c == '1';
        }
        if (!p[0].revents) continue;
        struct input_event e;
        if (read(fd, &e, sizeof e) != sizeof e) break;
        if (e.type == EV_KEY && e.code == BTN_LEFT && e.value < 2 && (tapping || (e.value && (held || frozen)))) {
            /* o clique real cancelaria os toques: vira um toque também */
            tapping = e.value;
            printf("C %d 0\n", tapping);
        } else if (e.type == EV_KEY && e.code == BTN_RIGHT) {
            held = e.value != 0;
            printf("R %d 0\n", held);
        } else if (held && e.type == EV_REL && e.code == REL_X) {
            dx += e.value;
        } else if (held && e.type == EV_REL && e.code == REL_Y) {
            dy += e.value;
        } else if (frozen && e.type == EV_REL && (e.code == REL_X || e.code == REL_Y)) {
            /* mexer o mouse agora cancelaria o toque do analógico */
        } else if (e.type == EV_KEY || e.type == EV_REL || e.type == EV_SYN) {
            if (write(out, &e, sizeof e) < 0) break;
        }
        if (e.type == EV_SYN && (dx || dy)) {
            printf("M %d %d\n", dx, dy);
            dx = dy = 0;
        }
        if (fflush(stdout) != 0) break;
    }
    ioctl(fd, EVIOCGRAB, 0);
    ioctl(out, UI_DEV_DESTROY);
    return 0;
}
