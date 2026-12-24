package com.kakao.sdk.user
import com.kakao.sdk.auth.model.OAuthToken
class UserApiClient { companion object { val instance = UserApiClient() }
 fun isKakaoTalkLoginAvailable(c: android.content.Context) = false
 fun loginWithKakaoTalk(c: android.content.Context, callback: (OAuthToken?, Throwable?) -> Unit) {}
 fun loginWithKakaoAccount(c: android.content.Context, callback: (OAuthToken?, Throwable?) -> Unit) {}
 fun logout(cb: (Throwable?) -> Unit) {}
 fun unlink(cb: (Throwable?) -> Unit) {} }
