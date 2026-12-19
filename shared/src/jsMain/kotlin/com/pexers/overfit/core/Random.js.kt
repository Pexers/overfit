package com.pexers.overfit.core

internal actual fun secureRandomBytes(size: Int): ByteArray =
    js("crypto.getRandomValues(new Int8Array(size))").unsafeCast<ByteArray>()
