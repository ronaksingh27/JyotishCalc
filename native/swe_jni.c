/*
 * Thin JNI bridge between Kotlin (com.jyotishcalc.engine.SwissEph) and the
 * official Swiss Ephemeris C library. Every function is a direct, allocation-free
 * pass-through; all astrology logic lives in Kotlin.
 *
 * Swiss Ephemeris is compiled with thread-local state (__thread), and the Kotlin
 * side additionally serialises calls, so this bridge holds no global state itself.
 */
#include <jni.h>
#include <math.h>
#include "swisseph/swephexp.h"

#define FN(name) Java_com_jyotishcalc_engine_SwissEph_##name

JNIEXPORT void JNICALL FN(nSetEphePath)(JNIEnv *env, jclass cls, jstring path) {
    if (path == NULL) { swe_set_ephe_path(NULL); return; }
    const char *p = (*env)->GetStringUTFChars(env, path, NULL);
    swe_set_ephe_path((char *) p);
    (*env)->ReleaseStringUTFChars(env, path, p);
}

JNIEXPORT void JNICALL FN(nSetSidMode)(JNIEnv *env, jclass cls, jint mode) {
    swe_set_sid_mode(mode, 0, 0);
}

/* out[0..5] = lon, lat, dist, lonSpeed, latSpeed, distSpeed. Returns retflag (<0 = error). */
JNIEXPORT jint JNICALL FN(nCalcUt)(JNIEnv *env, jclass cls, jdouble jdUt, jint ipl,
                                   jint flags, jdoubleArray out) {
    double xx[6];
    char serr[AS_MAXCH];
    int32 ret = swe_calc_ut(jdUt, ipl, flags, xx, serr);
    (*env)->SetDoubleArrayRegion(env, out, 0, 6, xx);
    return ret;
}

/* cusps: 13 doubles (index 1..12 used), ascmc: 10 doubles. */
JNIEXPORT jint JNICALL FN(nHouses)(JNIEnv *env, jclass cls, jdouble jdUt, jint flags,
                                   jdouble lat, jdouble lon, jint hsys,
                                   jdoubleArray cusps, jdoubleArray ascmc) {
    double c[13], a[10];
    int ret = swe_houses_ex(jdUt, flags, lat, lon, hsys, c, a);
    (*env)->SetDoubleArrayRegion(env, cusps, 0, 13, c);
    (*env)->SetDoubleArrayRegion(env, ascmc, 0, 10, a);
    return ret;
}

JNIEXPORT jdouble JNICALL FN(nAyanamsaUt)(JNIEnv *env, jclass cls, jdouble jdUt, jint flags) {
    double aya = 0;
    char serr[AS_MAXCH];
    if (swe_get_ayanamsa_ex_ut(jdUt, flags, &aya, serr) < 0) return NAN;
    return aya;
}

/* Next rise/set of body after jdUt. Returns JD UT, or NaN if none (polar day/night) or error. */
JNIEXPORT jdouble JNICALL FN(nRiseTrans)(JNIEnv *env, jclass cls, jdouble jdUt, jint ipl,
                                         jint epheFlag, jint rsmi,
                                         jdouble lon, jdouble lat, jdouble alt) {
    double geopos[3] = {lon, lat, alt};
    double tret = 0;
    char serr[AS_MAXCH];
    int ret = swe_rise_trans(jdUt, ipl, NULL, epheFlag, rsmi, geopos, 1013.25, 15.0, &tret, serr);
    if (ret != 0) return NAN;
    return tret;
}

JNIEXPORT jstring JNICALL FN(nVersion)(JNIEnv *env, jclass cls) {
    char v[AS_MAXCH];
    swe_version(v);
    return (*env)->NewStringUTF(env, v);
}
