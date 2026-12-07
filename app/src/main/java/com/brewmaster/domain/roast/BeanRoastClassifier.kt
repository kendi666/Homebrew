package com.brewmaster.domain.roast

import com.brewmaster.domain.model.RoastClass

/**
 * The only place a bean photo becomes a roast class.
 *
 * There is no server yet, so this returns null and the screen asks which class
 * it is. A later call belongs in this function. Do not put an API key here.
 * Do not read a roast name printed on the photo. The picture is lighting only.
 * A phone photo cannot measure Agtron, so the result is a class or nothing.
 */
object BeanRoastClassifier {
    suspend fun classify(@Suppress("UNUSED_PARAMETER") jpegBytes: ByteArray): RoastClass? = null
}
