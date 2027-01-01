#define _GNU_SOURCE
#include <dlfcn.h>
#include <fcntl.h>
#include <signal.h>
#include <stdint.h>
#include <string.h>
#include <unistd.h>
#include <unwind.h>
#include <jni.h>

static char crash_path[512];
static char alt_stack[64 * 1024];
static volatile sig_atomic_t handling = 0;

struct trace_state {
    int fd;
    int index;
};

static void write_all(int fd, const char *text) {
    size_t left = strlen(text);
    while (left > 0) {
        ssize_t wrote = write(fd, text, left);
        if (wrote <= 0) return;
        text += wrote;
        left -= (size_t)wrote;
    }
}

static void write_hex(int fd, uintptr_t value) {
    char buf[2 + sizeof(uintptr_t) * 2];
    static const char digits[] = "0123456789abcdef";
    int n = (int)sizeof(uintptr_t) * 2;
    buf[0] = '0';
    buf[1] = 'x';
    for (int i = 0; i < n; i++) {
        buf[2 + i] = digits[(value >> ((n - 1 - i) * 4)) & 0xf];
    }
    write(fd, buf, (size_t)(2 + n));
}

static void write_dec(int fd, int value) {
    char buf[16];
    int n = 0;
    unsigned int v = value < 0 ? (unsigned int)(-value) : (unsigned int)value;
    if (value < 0) write(fd, "-", 1);
    if (v == 0) {
        write(fd, "0", 1);
        return;
    }
    while (v > 0 && n < (int)sizeof(buf)) {
        buf[n++] = (char)('0' + (v % 10));
        v /= 10;
    }
    while (n > 0) write(fd, &buf[--n], 1);
}

static const char *signal_name(int sig) {
    switch (sig) {
        case SIGSEGV: return "SIGSEGV";
        case SIGABRT: return "SIGABRT";
        case SIGBUS: return "SIGBUS";
        case SIGILL: return "SIGILL";
        case SIGFPE: return "SIGFPE";
        default: return "SIGNAL";
    }
}

static _Unwind_Reason_Code on_frame(struct _Unwind_Context *ctx, void *arg) {
    struct trace_state *state = arg;
    uintptr_t pc = _Unwind_GetIP(ctx);
    if (pc == 0) return _URC_NO_REASON;
    write_all(state->fd, "#");
    write_dec(state->fd, state->index++);
    write_all(state->fd, " pc ");
    write_hex(state->fd, pc);
    Dl_info info;
    memset(&info, 0, sizeof(info));
    if (dladdr((void *)pc, &info) && info.dli_fname) {
        write_all(state->fd, " ");
        write_all(state->fd, info.dli_fname);
        if (info.dli_sname) {
            write_all(state->fd, " ");
            write_all(state->fd, info.dli_sname);
            write_all(state->fd, "+");
            write_hex(state->fd, pc - (uintptr_t)info.dli_saddr);
        }
    }
    write_all(state->fd, "\n");
    return state->index >= 32 ? _URC_END_OF_STACK : _URC_NO_REASON;
}

static void crash_handler(int sig, siginfo_t *info, void *context) {
    (void)context;
    if (handling) {
        signal(sig, SIG_DFL);
        raise(sig);
        return;
    }
    handling = 1;
    int fd = open(crash_path[0] ? crash_path : "last_crash.txt", O_WRONLY | O_CREAT | O_TRUNC, 0600);
    if (fd >= 0) {
        write_all(fd, "native crash\nsignal ");
        write_dec(fd, sig);
        write_all(fd, " ");
        write_all(fd, signal_name(sig));
        write_all(fd, "\nfault ");
        write_hex(fd, info ? (uintptr_t)info->si_addr : 0);
        write_all(fd, "\nbacktrace:\n");
        struct trace_state state = { fd, 0 };
        _Unwind_Backtrace(on_frame, &state);
        fsync(fd);
        close(fd);
    }
    signal(sig, SIG_DFL);
    raise(sig);
}

static void install_one(int sig) {
    struct sigaction action;
    memset(&action, 0, sizeof(action));
    action.sa_sigaction = crash_handler;
    sigemptyset(&action.sa_mask);
    action.sa_flags = SA_SIGINFO | SA_ONSTACK;
    sigaction(sig, &action, NULL);
}

JNIEXPORT void JNICALL
Java_app_lanternloom_game_NativeCrash_install(JNIEnv *env, jobject thiz, jstring path) {
    (void)thiz;
    const char *text = (*env)->GetStringUTFChars(env, path, NULL);
    if (text) {
        strncpy(crash_path, text, sizeof(crash_path) - 1);
        crash_path[sizeof(crash_path) - 1] = 0;
        (*env)->ReleaseStringUTFChars(env, path, text);
    }
    stack_t stack;
    memset(&stack, 0, sizeof(stack));
    stack.ss_sp = alt_stack;
    stack.ss_size = sizeof(alt_stack);
    sigaltstack(&stack, NULL);
    install_one(SIGSEGV);
    install_one(SIGABRT);
    install_one(SIGBUS);
    install_one(SIGILL);
    install_one(SIGFPE);
}
