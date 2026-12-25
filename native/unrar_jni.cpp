
#include <jni.h>
#include <cstring>
#include <cstdint>
#include <string>
#include <vector>

#include "raros.hpp"
#include "dll.hpp"

static std::string utf32ToUtf8(const wchar_t *w, size_t len) {
    std::string out;
    out.reserve(len * 3);
    for (size_t i = 0; i < len; i++) {
        uint32_t cp = (uint32_t) w[i];
        if (cp == 0) {
            break;
        }
        if (cp < 0x80) {
            out.push_back((char) cp);
        } else if (cp < 0x800) {
            out.push_back((char) (0xC0 | (cp >> 6)));
            out.push_back((char) (0x80 | (cp & 0x3F)));
        } else if (cp < 0x10000) {
            out.push_back((char) (0xE0 | (cp >> 12)));
            out.push_back((char) (0x80 | ((cp >> 6) & 0x3F)));
            out.push_back((char) (0x80 | (cp & 0x3F)));
        } else {
            out.push_back((char) (0xF0 | (cp >> 18)));
            out.push_back((char) (0x80 | ((cp >> 12) & 0x3F)));
            out.push_back((char) (0x80 | ((cp >> 6) & 0x3F)));
            out.push_back((char) (0x80 | (cp & 0x3F)));
        }
    }
    return out;
}

static std::wstring utf8ToUtf32(const std::string &s) {
    std::wstring out;
    size_t i = 0;
    while (i < s.size()) {
        unsigned char c = (unsigned char) s[i];
        uint32_t cp;
        int extra;
        if (c < 0x80) {
            cp = c;
            extra = 0;
        } else if ((c & 0xE0) == 0xC0) {
            cp = c & 0x1F;
            extra = 1;
        } else if ((c & 0xF0) == 0xE0) {
            cp = c & 0x0F;
            extra = 2;
        } else if ((c & 0xF8) == 0xF0) {
            cp = c & 0x07;
            extra = 3;
        } else {
            cp = 0xFFFD;
            extra = 0;
        }
        i++;
        for (int k = 0; k < extra && i < s.size(); k++, i++) {
            cp = (cp << 6) | (s[i] & 0x3F);
        }
        out.push_back((wchar_t) cp);
    }
    return out;
}

static std::string jstringToUtf8(JNIEnv *env, jstring js) {
    std::string out;
    if (js == nullptr) {
        return out;
    }
    const jchar *chars = env->GetStringChars(js, nullptr);
    jsize len = env->GetStringLength(js);
    if (chars == nullptr) {
        return out;
    }
    for (jsize i = 0; i < len; i++) {
        uint32_t cp = chars[i];
        if (cp >= 0xD800 && cp <= 0xDBFF && i + 1 < len) {
            uint32_t low = chars[i + 1];
            if (low >= 0xDC00 && low <= 0xDFFF) {
                cp = 0x10000 + ((cp - 0xD800) << 10) + (low - 0xDC00);
                i++;
            }
        }
        std::wstring tmp;
        tmp.push_back((wchar_t) cp);
        out += utf32ToUtf8(tmp.c_str(), 1);
    }
    env->ReleaseStringChars(js, chars);
    return out;
}

static jstring utf8ToJString(JNIEnv *env, const std::string &s) {
    std::wstring wide = utf8ToUtf32(s);
    std::vector<jchar> utf16;
    utf16.reserve(wide.size());
    for (size_t i = 0; i < wide.size(); i++) {
        uint32_t cp = (uint32_t) wide[i];
        if (cp >= 0x10000) {
            cp -= 0x10000;
            utf16.push_back((jchar) (0xD800 + (cp >> 10)));
            utf16.push_back((jchar) (0xDC00 + (cp & 0x3FF)));
        } else {
            utf16.push_back((jchar) cp);
        }
    }
    return env->NewString(utf16.empty() ? nullptr : &utf16[0], (jsize) utf16.size());
}

struct PasswordContext {
    std::wstring password;
};

static std::wstring jstringToWstring(JNIEnv *env, jstring js) {
    std::string utf8 = jstringToUtf8(env, js);
    return utf8ToUtf32(utf8);
}

static int CALLBACK fillPassword(UINT msg, LPARAM userData, LPARAM param1, LPARAM param2) {
    PasswordContext *ctx = (PasswordContext *) userData;

    if (msg == UCM_NEEDPASSWORDW) {
        if (ctx == nullptr || ctx->password.empty() || param1 == 0 || param2 <= 1) {
            return -1;
        }
        wchar_t *buf = (wchar_t *) param1;
        size_t maxLen = (size_t) param2 - 1;
        size_t n = ctx->password.size();
        if (n > maxLen) {
            n = maxLen;
        }
        for (size_t i = 0; i < n; i++) {
            buf[i] = ctx->password[i];
        }
        buf[n] = 0;
        return 0;
    }
    if (msg == UCM_NEEDPASSWORD) {
        if (ctx == nullptr || ctx->password.empty() || param1 == 0 || param2 <= 1) {
            return -1;
        }

        char *buf = (char *) param1;
        size_t maxLen = (size_t) param2 - 1;
        size_t n = ctx->password.size();
        if (n > maxLen) {
            n = maxLen;
        }
        for (size_t i = 0; i < n; i++) {
            if (ctx->password[i] > 0x7F) {
                return -1;
            }
            buf[i] = (char) ctx->password[i];
        }
        buf[n] = 0;
        return 0;
    }
    return 0;
}

static int CALLBACK validatePasswordCallback(UINT msg, LPARAM userData, LPARAM param1, LPARAM param2) {
    if (msg == UCM_NEEDPASSWORD || msg == UCM_NEEDPASSWORDW) {
        return fillPassword(msg, userData, param1, param2);
    }
    if (msg == UCM_PROCESSDATA) {
        return -1;
    }
    return 0;
}

static std::string openErrorText(int code) {
    if (code == 22) {
        return "RAR_NEED_PASSWORD";
    }
    if (code == 24) {
        return "RAR_WRONG_PASSWORD";
    }
    if (code == 13 || code == 12) {

        return "RAR_BAD_ARCHIVE";
    }
    if (code == 15) {
        return "RAR_EOPEN";
    }
    return "RAR_ERROR_" + std::to_string(code);
}

static void throwJava(JNIEnv *env, const char *className, const std::string &msg) {
    jclass cls = env->FindClass(className);
    if (cls != nullptr) {
        env->ThrowNew(cls, msg.c_str());
    }
}

static int64_t fileTimeToUnixMs(uint64_t ft) {
    if (ft == 0) {
        return 0;
    }
    int64_t ms = (int64_t) (ft / 10000ULL) - 11644473600000LL;
    return ms < 0 ? 0 : ms;
}

static const char RECORD_SEP = '\x1f';

static const int FLAG_DIR = 1;
static const int FLAG_ENCRYPTED = 2;
static const int FLAG_LINK = 4;
static const int FLAG_SPLIT = 8;

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_hm_filemanager_base_RarNative_nativeList(JNIEnv *env, jclass clazz, jstring jPath, jstring jPassword) {
    (void) clazz;
    std::string path = jstringToUtf8(env, jPath);
    std::wstring widePath = utf8ToUtf32(path);
    PasswordContext pwdCtx;
    pwdCtx.password = jstringToWstring(env, jPassword);

    RAROpenArchiveDataEx openData;
    memset(&openData, 0, sizeof(openData));
    openData.ArcName = (char *) path.c_str();
    openData.ArcNameW = (wchar_t *) widePath.c_str();
    openData.OpenMode = RAR_OM_LIST;
    openData.OpFlags = ROADOF_SHARED;
    openData.Callback = fillPassword;
    openData.UserData = (LPARAM) &pwdCtx;

    HANDLE handle = RAROpenArchiveEx(&openData);
    if (handle == nullptr) {
        throwJava(env, "java/lang/IllegalStateException", openErrorText((int) openData.OpenResult));
        return nullptr;
    }

    std::vector<std::string> records;
    std::string firstEncryptedName;
    std::vector<wchar_t> longNameBuf(4096);
    while (true) {
        RARHeaderDataEx hd;
        memset(&hd, 0, sizeof(hd));
        hd.FileNameEx = &longNameBuf[0];
        hd.FileNameExSize = (unsigned int) longNameBuf.size();
        longNameBuf[0] = 0;

        int code = RARReadHeaderEx(handle, &hd);
        if (code == ERAR_END_ARCHIVE) {
            break;
        }
        if (code != ERAR_SUCCESS) {
            RARCloseArchive(handle);
            throwJava(env, "java/lang/IllegalStateException", openErrorText(code));
            return nullptr;
        }
        std::string name = utf32ToUtf8(
                (hd.FileNameEx != nullptr && hd.FileNameEx[0] != 0) ? hd.FileNameEx : hd.FileNameW,
                wcslen((hd.FileNameEx != nullptr && hd.FileNameEx[0] != 0) ? hd.FileNameEx : hd.FileNameW));

        int flags = 0;
        if ((hd.Flags & RHDF_DIRECTORY) != 0) {
            flags |= FLAG_DIR;
        }
        if ((hd.Flags & RHDF_ENCRYPTED) != 0) {
            flags |= FLAG_ENCRYPTED;
            if (firstEncryptedName.empty()) {
                firstEncryptedName = name;
            }
        }
        if (hd.RedirType != 0) {
            flags |= FLAG_LINK;
        }
        if ((hd.Flags & (RHDF_SPLITBEFORE | RHDF_SPLITAFTER)) != 0) {
            flags |= FLAG_SPLIT;
        }
        uint64_t size = (((uint64_t) hd.UnpSizeHigh) << 32) | (uint64_t) hd.UnpSize;
        uint64_t packedSize = (((uint64_t) hd.PackSizeHigh) << 32) | (uint64_t) hd.PackSize;
        uint64_t rawTime = (((uint64_t) hd.MtimeHigh) << 32) | (uint64_t) hd.MtimeLow;
        int64_t mtimeMs = fileTimeToUnixMs(rawTime);

        std::string record = name;
        record.push_back(RECORD_SEP);
        record += std::to_string(flags);
        record.push_back(RECORD_SEP);
        record += std::to_string(size);
        record.push_back(RECORD_SEP);
        record += std::to_string(packedSize);
        record.push_back(RECORD_SEP);
        record += std::to_string(mtimeMs);
        record.push_back(RECORD_SEP);
        record += std::to_string((unsigned int) hd.FileCRC);
        records.push_back(record);

        code = RARProcessFile(handle, RAR_SKIP, nullptr, nullptr);
        if (code != ERAR_SUCCESS) {
            RARCloseArchive(handle);
            throwJava(env, "java/lang/IllegalStateException", openErrorText(code));
            return nullptr;
        }
    }
    RARCloseArchive(handle);

    if (!firstEncryptedName.empty() && !pwdCtx.password.empty()) {
        RAROpenArchiveDataEx checkData;
        memset(&checkData, 0, sizeof(checkData));
        checkData.ArcName = (char *) path.c_str();
        checkData.ArcNameW = (wchar_t *) widePath.c_str();
        checkData.OpenMode = RAR_OM_EXTRACT;
        checkData.OpFlags = ROADOF_SHARED;
        checkData.Callback = validatePasswordCallback;
        checkData.UserData = (LPARAM) &pwdCtx;
        HANDLE checkHandle = RAROpenArchiveEx(&checkData);
        if (checkHandle == nullptr) {
            throwJava(env, "java/lang/IllegalStateException", openErrorText((int) checkData.OpenResult));
            return nullptr;
        }
        int checkResult = 0;
        std::vector<wchar_t> checkNameBuf(4096);
        while (true) {
            RARHeaderDataEx chd;
            memset(&chd, 0, sizeof(chd));
            chd.FileNameEx = &checkNameBuf[0];
            chd.FileNameExSize = (unsigned int) checkNameBuf.size();
            checkNameBuf[0] = 0;
            int rc = RARReadHeaderEx(checkHandle, &chd);
            if (rc != ERAR_SUCCESS) {
                checkResult = (rc == ERAR_END_ARCHIVE) ? 0 : rc;
                break;
            }
            const wchar_t *cname =
                    (chd.FileNameEx != nullptr && chd.FileNameEx[0] != 0) ? chd.FileNameEx : chd.FileNameW;
            std::string curName = utf32ToUtf8(cname, wcslen(cname));
            if (curName == firstEncryptedName) {
                int pc = RARProcessFile(checkHandle, RAR_TEST, nullptr, nullptr);

                if (pc == ERAR_BAD_PASSWORD || pc == ERAR_MISSING_PASSWORD || pc == ERAR_BAD_DATA) {
                    checkResult = ERAR_BAD_PASSWORD;
                }
                break;
            }
            int sc = RARProcessFile(checkHandle, RAR_SKIP, nullptr, nullptr);
            if (sc != ERAR_SUCCESS) {
                checkResult = sc;
                break;
            }
        }
        RARCloseArchive(checkHandle);
        if (checkResult == ERAR_BAD_PASSWORD || checkResult == ERAR_MISSING_PASSWORD) {
            throwJava(env, "java/lang/IllegalStateException", "RAR_WRONG_PASSWORD");
            return nullptr;
        }
        if (checkResult != 0) {
            throwJava(env, "java/lang/IllegalStateException", openErrorText(checkResult));
            return nullptr;
        }
    }

    jclass strClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray((jsize) records.size(), strClass, nullptr);
    if (result == nullptr) {
        return nullptr;
    }
    for (size_t i = 0; i < records.size(); i++) {
        jstring item = utf8ToJString(env, records[i]);
        env->SetObjectArrayElement(result, (jsize) i, item);
        env->DeleteLocalRef(item);
    }
    return result;
}

struct ExtractContext {
    JNIEnv *env;
    std::wstring password;
    jobject callback;
    jmethodID midStart;
    jmethodID midData;
    jmethodID midEnd;
    bool deliverData;
    bool javaError;
};

static int CALLBACK rarExtractCallback(UINT msg, LPARAM userData, LPARAM param1, LPARAM param2) {
    ExtractContext *ctx = (ExtractContext *) userData;
    if (msg == UCM_NEEDPASSWORD || msg == UCM_NEEDPASSWORDW) {
        PasswordContext pwdCtx;
        pwdCtx.password = ctx->password;
        return fillPassword(msg, (LPARAM) &pwdCtx, param1, param2);
    }
    if (msg == UCM_PROCESSDATA) {
        if (!ctx->deliverData) {
            return 0;
        }
        int length = (int) param2;
        if (length <= 0) {
            return 0;
        }
        jbyteArray arr = ctx->env->NewByteArray(length);
        if (arr == nullptr) {
            ctx->javaError = true;
            return -1;
        }
        ctx->env->SetByteArrayRegion(arr, 0, length, (const jbyte *) param1);
        ctx->env->CallVoidMethod(ctx->callback, ctx->midData, arr, (jint) length);
        ctx->env->DeleteLocalRef(arr);
        if (ctx->env->ExceptionCheck()) {
            ctx->javaError = true;
            return -1;
        }
        return 0;
    }
    return 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_hm_filemanager_base_RarNative_nativeExtract(JNIEnv *env, jclass clazz, jstring jPath,
                                                     jstring jPassword, jobject callback) {
    (void) clazz;
    std::string path = jstringToUtf8(env, jPath);
    std::wstring widePath = utf8ToUtf32(path);

    ExtractContext ctx;
    ctx.env = env;
    ctx.password = jstringToWstring(env, jPassword);
    ctx.callback = callback;
    ctx.midStart = nullptr;
    ctx.midData = nullptr;
    ctx.midEnd = nullptr;
    ctx.deliverData = false;
    ctx.javaError = false;
    jclass cbClass = env->GetObjectClass(callback);
    ctx.midStart = env->GetMethodID(cbClass, "onEntryStart", "(Ljava/lang/String;IJJ)Z");
    ctx.midData = env->GetMethodID(cbClass, "onEntryData", "([BI)V");
    ctx.midEnd = env->GetMethodID(cbClass, "onEntryEnd", "(I)V");
    if (ctx.midStart == nullptr || ctx.midData == nullptr || ctx.midEnd == nullptr) {
        return utf8ToJString(env, "RAR 回调接口不匹配");
    }

    RAROpenArchiveDataEx openData;
    memset(&openData, 0, sizeof(openData));
    openData.ArcName = (char *) path.c_str();
    openData.ArcNameW = (wchar_t *) widePath.c_str();
    openData.OpenMode = RAR_OM_EXTRACT;
    openData.OpFlags = ROADOF_SHARED;
    openData.Callback = rarExtractCallback;
    openData.UserData = (LPARAM) &ctx;

    HANDLE handle = RAROpenArchiveEx(&openData);
    if (handle == nullptr) {
        return utf8ToJString(env, openErrorText((int) openData.OpenResult));
    }

    std::string fatal;
    std::vector<wchar_t> longNameBuf(4096);
    while (true) {
        RARHeaderDataEx hd;
        memset(&hd, 0, sizeof(hd));
        hd.FileNameEx = &longNameBuf[0];
        hd.FileNameExSize = (unsigned int) longNameBuf.size();
        longNameBuf[0] = 0;

        int code = RARReadHeaderEx(handle, &hd);
        if (code == ERAR_END_ARCHIVE) {
            break;
        }
        if (code != ERAR_SUCCESS) {
            fatal = openErrorText(code);
            break;
        }
        const wchar_t *namePtr =
                (hd.FileNameEx != nullptr && hd.FileNameEx[0] != 0) ? hd.FileNameEx : hd.FileNameW;
        std::string name = utf32ToUtf8(namePtr, wcslen(namePtr));
        int flags = 0;
        if ((hd.Flags & RHDF_DIRECTORY) != 0) {
            flags |= FLAG_DIR;
        }
        if ((hd.Flags & RHDF_ENCRYPTED) != 0) {
            flags |= FLAG_ENCRYPTED;
        }
        if (hd.RedirType != 0) {
            flags |= FLAG_LINK;
        }
        if ((hd.Flags & (RHDF_SPLITBEFORE | RHDF_SPLITAFTER)) != 0) {
            flags |= FLAG_SPLIT;
        }
        uint64_t size = (((uint64_t) hd.UnpSizeHigh) << 32) | (uint64_t) hd.UnpSize;
        jstring nameJ = utf8ToJString(env, name);
        ctx.deliverData = false;
        jboolean want = env->CallBooleanMethod(callback, ctx.midStart, nameJ, (jint) flags,
                                               (jlong) size, (jlong) (unsigned int) hd.FileCRC);
        env->DeleteLocalRef(nameJ);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            fatal = "RAR 回调处理开始失败";
            break;
        }
        bool isDir = (flags & FLAG_DIR) != 0;
        bool encrypted = (flags & FLAG_ENCRYPTED) != 0;
        if (want && !isDir) {

            (void) encrypted;
            ctx.deliverData = true;
            int processCode = RARProcessFile(handle, RAR_TEST, nullptr, nullptr);
            ctx.deliverData = false;
            if (ctx.javaError) {
                env->ExceptionClear();
                fatal = "写入解压数据时出错";
                break;
            }
            env->CallVoidMethod(callback, ctx.midEnd, (jint) processCode);
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                fatal = "RAR 回调处理结束失败";
                break;
            }
        } else {

            int skipCode = RARProcessFile(handle, RAR_SKIP, nullptr, nullptr);
            if (ctx.javaError) {
                env->ExceptionClear();
                fatal = "跳过 RAR 条目时出错";
                break;
            }
            if (skipCode != ERAR_SUCCESS) {
                fatal = openErrorText(skipCode);
                break;
            }
        }
        if (ctx.javaError) {
            env->ExceptionClear();
            fatal = "RAR 数据回调失败";
            break;
        }
    }
    RARCloseArchive(handle);
    if (fatal.empty()) {
        return nullptr;
    }
    return utf8ToJString(env, fatal);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_hm_filemanager_base_RarNative_nativeTest(JNIEnv *env, jclass clazz, jstring jPath, jstring jPassword) {
    (void) clazz;
    std::string path = jstringToUtf8(env, jPath);
    std::wstring widePath = utf8ToUtf32(path);
    PasswordContext pwdCtx;
    pwdCtx.password = jstringToWstring(env, jPassword);

    RAROpenArchiveDataEx openData;
    memset(&openData, 0, sizeof(openData));
    openData.ArcName = (char *) path.c_str();
    openData.ArcNameW = (wchar_t *) widePath.c_str();
    openData.OpenMode = RAR_OM_LIST;
    openData.OpFlags = ROADOF_SHARED;
    openData.Callback = fillPassword;
    openData.UserData = (LPARAM) &pwdCtx;

    HANDLE handle = RAROpenArchiveEx(&openData);
    if (handle == nullptr) {
        return utf8ToJString(env, openErrorText((int) openData.OpenResult));
    }

    std::string fatal;
    std::vector<wchar_t> longNameBuf(4096);
    while (true) {
        RARHeaderDataEx hd;
        memset(&hd, 0, sizeof(hd));
        hd.FileNameEx = &longNameBuf[0];
        hd.FileNameExSize = (unsigned int) longNameBuf.size();
        longNameBuf[0] = 0;

        int code = RARReadHeaderEx(handle, &hd);
        if (code == ERAR_END_ARCHIVE) {
            break;
        }
        if (code != ERAR_SUCCESS) {
            fatal = openErrorText(code);
            break;
        }

        int testCode = RARProcessFile(handle, RAR_TEST, nullptr, nullptr);
        if (testCode != ERAR_SUCCESS) {
            fatal = openErrorText(testCode);
            break;
        }
    }
    RARCloseArchive(handle);
    return utf8ToJString(env, fatal.empty() ? "OK" : fatal);
}
