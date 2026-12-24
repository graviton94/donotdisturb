package com.kakao.sdk.common.model
enum class ClientErrorCause { Cancelled }
class ClientError(val reason: ClientErrorCause) : RuntimeException()
