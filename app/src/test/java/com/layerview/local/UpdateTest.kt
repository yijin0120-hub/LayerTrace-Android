// SPDX-License-Identifier: Apache-2.0
package com.layerview.local

import org.junit.Assert.*
import org.junit.Test

class UpdateTest {
    private val digest = "a".repeat(64)
    private val valid = """{"packageName":"com.layerview.local","versionName":"0.2.0","versionCode":4,"size":100,"notes":"更新","sha256":"$digest","downloadUrl":"https://fujiezi.com/downloads/layertrace/android/$digest.apk"}"""
    @Test fun checkVersion() {
        val item=parseRelease(valid)
        assertTrue(offerRelease(item,3,0,false))
        assertFalse(offerRelease(item,3,4,false))
        assertTrue(offerRelease(item,3,4,true))
        assertFalse(offerRelease(item,4,0,true))
        assertFalse(offerRelease(item,5,0,false))
        assertFalse(offerRelease(null,3,0,true))
    }
    @Test fun rejectUntrustedOrMalformed() {
        for (input in listOf("{}",valid.replace("fujiezi.com","other.invalid"),valid.replace("https:","http:"),
            valid.replace("com.layerview.local","com.other"),valid.replace(digest,"abc"),
            valid.replace(":4,",":4.5,"),valid.replace(":100,",":0,"))) {
            assertThrows(Exception::class.java) { parseRelease(input) }
        }
    }
}
