#include <EGL/egl.h>
#include <GLES2/gl2.h>
#include <GLES3/gl3.h>
#include <sys/system_properties.h>
#include <cstring>
#include <mutex>
#include <string>
#include <unordered_map>

using GetNextProc = void* (*)(void*, const char*);
using EGLFuncPointer = __eglMustCastToProperFunctionPointerType;
static std::unordered_map<std::string, EGLFuncPointer> g_next;
static std::mutex g_mutex;

static std::string currentMode() {
    char value[PROP_VALUE_MAX] = {};
    __system_property_get("debug.zayon.burik.mode", value);
    return value;
}

static GLint filterFor(GLenum pname, GLint requested) {
    const std::string mode = currentMode();
    if (mode == "retro") {
        if (pname == GL_TEXTURE_MIN_FILTER) return GL_NEAREST_MIPMAP_NEAREST;
        if (pname == GL_TEXTURE_MAG_FILTER) return GL_NEAREST;
    } else if (mode == "smooth") {
        if (pname == GL_TEXTURE_MIN_FILTER) return GL_LINEAR_MIPMAP_LINEAR;
        if (pname == GL_TEXTURE_MAG_FILTER) return GL_LINEAR;
    }
    return requested;
}

static void layerTexParameteri(GLenum target, GLenum pname, GLint param) {
    using Fn = void (*)(GLenum, GLenum, GLint);
    Fn next = reinterpret_cast<Fn>(g_next["glTexParameteri"]);
    if (next) next(target, pname, filterFor(pname, param));
}

static void layerTexParameterf(GLenum target, GLenum pname, GLfloat param) {
    using Fn = void (*)(GLenum, GLenum, GLfloat);
    Fn next = reinterpret_cast<Fn>(g_next["glTexParameterf"]);
    if (!next) return;
    const GLint adjusted = filterFor(pname, static_cast<GLint>(param));
    next(target, pname, static_cast<GLfloat>(adjusted));
}

static void layerSamplerParameteri(GLuint sampler, GLenum pname, GLint param) {
    using Fn = void (*)(GLuint, GLenum, GLint);
    Fn next = reinterpret_cast<Fn>(g_next["glSamplerParameteri"]);
    if (next) next(sampler, pname, filterFor(pname, param));
}

static void layerSamplerParameterf(GLuint sampler, GLenum pname, GLfloat param) {
    using Fn = void (*)(GLuint, GLenum, GLfloat);
    Fn next = reinterpret_cast<Fn>(g_next["glSamplerParameterf"]);
    if (!next) return;
    const GLint adjusted = filterFor(pname, static_cast<GLint>(param));
    next(sampler, pname, static_cast<GLfloat>(adjusted));
}

extern "C" __attribute__((visibility("default")))
void AndroidGLESLayer_Initialize(void*, GetNextProc) {}

extern "C" __attribute__((visibility("default")))
void* AndroidGLESLayer_GetProcAddress(const char* name, EGLFuncPointer next) {
    if (!name || !next) return reinterpret_cast<void*>(next);
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!std::strcmp(name, "glTexParameteri")) {
        g_next[name] = next;
        return reinterpret_cast<void*>(layerTexParameteri);
    }
    if (!std::strcmp(name, "glTexParameterf")) {
        g_next[name] = next;
        return reinterpret_cast<void*>(layerTexParameterf);
    }
    if (!std::strcmp(name, "glSamplerParameteri")) {
        g_next[name] = next;
        return reinterpret_cast<void*>(layerSamplerParameteri);
    }
    if (!std::strcmp(name, "glSamplerParameterf")) {
        g_next[name] = next;
        return reinterpret_cast<void*>(layerSamplerParameterf);
    }
    return reinterpret_cast<void*>(next);
}
