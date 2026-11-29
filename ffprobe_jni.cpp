#include <jni.h>
#include <string>
#include <fstream>
#include <cstdint>
#include <android/log.h>

#define LOG_TAG "TmmMediaInfoJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

extern "C" JNIEXPORT jstring JNICALL
Java_com_tmmdroid_ultimate_core_mediainfo_FfprobeJniBridge_nativeProbeHeader(
        JNIEnv* env,
        jobject /* this */,
        jstring jFilePath) {
    const char* path = env->GetStringUTFChars(jFilePath, nullptr);
    if (!path) return env->NewStringUTF("{}");

    std::ifstream file(path, std::ios::binary);
    std::string container = "UNKNOWN";
    uint64_t fileSize = 0;

    if (file.is_open()) {
        file.seekg(0, std::ios::end);
        fileSize = static_cast<uint64_t>(file.tellg());
        file.seekg(0, std::ios::beg);

        unsigned char header[16] = {0};
        file.read(reinterpret_cast<char*>(header), sizeof(header));

        if (header[0] == 0x1A && header[1] == 0x45 && header[2] == 0xDF && header[3] == 0xA3) {
            container = "MKV";
        } else if (header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p') {
            container = "MP4";
        } else if (header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F') {
            container = "AVI";
        } else if (header[0] == 0x47) {
            container = "MPEG-TS";
        }
    }

    env->ReleaseStringUTFChars(jFilePath, path);

    std::string json = "{\"container\":\"" + container + "\",\"fileSize\":" + std::to_string(fileSize) + "}";
    return env->NewStringUTF(json.c_str());
}
