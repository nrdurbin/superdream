#include "game_host.h"
#include <android/log.h>
#include <jni.h>
#include <stdlib.h>
#include <string.h>

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "LanternLoom", __VA_ARGS__)

static int pending(JNIEnv *env) {
    return (*env)->ExceptionCheck(env) ? 1 : 0;
}

JNIEXPORT jboolean JNICALL
Java_app_lanternloom_game_NativeGame_boot(JNIEnv *env, jobject thiz, jstring rom, jstring save) {
    (void)thiz;
    if (!rom || !save || pending(env)) return JNI_FALSE;
    const char *rom_path = (*env)->GetStringUTFChars(env, rom, NULL);
    if (!rom_path || pending(env)) return JNI_FALSE;
    const char *save_path = (*env)->GetStringUTFChars(env, save, NULL);
    if (!save_path || pending(env)) {
        (*env)->ReleaseStringUTFChars(env, rom, rom_path);
        return JNI_FALSE;
    }
    int state = lantern_boot(rom_path, save_path);
    (*env)->ReleaseStringUTFChars(env, rom, rom_path);
    (*env)->ReleaseStringUTFChars(env, save, save_path);
    LOGI("boot state=%d %dx%d", state, lantern_width(), lantern_height());
    return state > 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_app_lanternloom_game_NativeGame_close(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    lantern_close();
}

JNIEXPORT void JNICALL
Java_app_lanternloom_game_NativeGame_step(JNIEnv *env, jobject thiz, jint buttons) {
    (void)env;
    (void)thiz;
    lantern_step(buttons);
}

JNIEXPORT jint JNICALL
Java_app_lanternloom_game_NativeGame_frame(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return lantern_frame();
}

JNIEXPORT jint JNICALL
Java_app_lanternloom_game_NativeGame_width(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return lantern_width();
}

JNIEXPORT jint JNICALL
Java_app_lanternloom_game_NativeGame_height(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return lantern_height();
}

JNIEXPORT jboolean JNICALL
Java_app_lanternloom_game_NativeGame_copyVideo(JNIEnv *env, jobject thiz, jobject buffer) {
    (void)thiz;
    if (!buffer || pending(env)) return JNI_FALSE;
    const uint32_t *video = lantern_video();
    int w = lantern_width(), h = lantern_height();
    if (!video || w <= 0 || h <= 0) return JNI_FALSE;
    void *dst = (*env)->GetDirectBufferAddress(env, buffer);
    if (!dst || pending(env)) return JNI_FALSE;
    jlong cap = (*env)->GetDirectBufferCapacity(env, buffer);
    size_t bytes = (size_t)w * (size_t)h * 4u;
    if (cap < (jlong)bytes) return JNI_FALSE;
    memcpy(dst, video, bytes);
    return JNI_TRUE;
}

JNIEXPORT jint JNICALL
Java_app_lanternloom_game_NativeGame_drainAudio(JNIEnv *env, jobject thiz, jshortArray pcm, jint frames) {
    (void)thiz;
    if (!pcm || frames <= 0 || pending(env)) return 0;
    jsize cap = (*env)->GetArrayLength(env, pcm);
    if (pending(env)) return 0;
    if (cap < frames * 2) frames = cap / 2;
    if (frames <= 0) return 0;
    int16_t *tmp = (int16_t *)malloc((size_t)frames * 2u * sizeof(int16_t));
    if (!tmp) return 0;
    lantern_drain_audio(tmp, frames);
    (*env)->SetShortArrayRegion(env, pcm, 0, frames * 2, tmp);
    free(tmp);
    if (pending(env)) return 0;
    return frames;
}

JNIEXPORT void JNICALL
Java_app_lanternloom_game_NativeGame_setHideRomText(JNIEnv *env, jobject thiz, jboolean hide) {
    (void)env;
    (void)thiz;
    lantern_set_hide_rom_text(hide ? 1 : 0);
}

JNIEXPORT jobjectArray JNICALL
Java_app_lanternloom_game_NativeGame_dialogue(JNIEnv *env, jobject thiz) {
    (void)thiz;
    if (pending(env)) return NULL;
    char speaker[16];
    char text[80];
    int page = 0;
    speaker[0] = 0;
    text[0] = 0;
    int open = lantern_dialogue(speaker, sizeof(speaker), text, sizeof(text), &page);
    if (!open) return NULL;
    if ((*env)->PushLocalFrame(env, 8) < 0) return NULL;
    jclass string_class = (*env)->FindClass(env, "java/lang/String");
    if (!string_class || pending(env)) {
        (*env)->PopLocalFrame(env, NULL);
        return NULL;
    }
    jobjectArray out = (*env)->NewObjectArray(env, 3, string_class, NULL);
    jstring open_text = (*env)->NewStringUTF(env, "1");
    jstring speaker_text = (*env)->NewStringUTF(env, speaker);
    jstring body_text = (*env)->NewStringUTF(env, text);
    if (!out || !open_text || !speaker_text || !body_text || pending(env)) {
        (*env)->PopLocalFrame(env, NULL);
        return NULL;
    }
    (*env)->SetObjectArrayElement(env, out, 0, open_text);
    (*env)->SetObjectArrayElement(env, out, 1, speaker_text);
    (*env)->SetObjectArrayElement(env, out, 2, body_text);
    if (pending(env)) {
        (*env)->PopLocalFrame(env, NULL);
        return NULL;
    }
    return (*env)->PopLocalFrame(env, out);
}

JNIEXPORT jfloatArray JNICALL
Java_app_lanternloom_game_NativeGame_markers(JNIEnv *env, jobject thiz) {
    (void)thiz;
    if (pending(env)) return NULL;
    if ((*env)->PushLocalFrame(env, 4) < 0) return NULL;
    LanternMarkers m;
    lantern_markers(&m);
    jfloatArray arr = (*env)->NewFloatArray(env, 7);
    if (!arr || pending(env)) {
        (*env)->PopLocalFrame(env, NULL);
        return NULL;
    }
    jfloat values[7] = {
        (jfloat)m.found,
        (jfloat)m.player_x, (jfloat)m.player_y,
        (jfloat)m.npc_x, (jfloat)m.npc_y,
        (jfloat)m.wisp_x, (jfloat)m.wisp_y
    };
    (*env)->SetFloatArrayRegion(env, arr, 0, 7, values);
    if (pending(env)) {
        (*env)->PopLocalFrame(env, NULL);
        return NULL;
    }
    return (*env)->PopLocalFrame(env, arr);
}
