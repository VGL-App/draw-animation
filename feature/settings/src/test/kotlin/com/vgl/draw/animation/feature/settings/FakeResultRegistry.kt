package com.vgl.draw.animation.feature.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider

/**
 * An [ActivityResultRegistry] that starts no activity. Each launch adds "launch" to [order], its request code to
 * [requestCodes] and its intent to [intents]. [answer] says what happens: [Answer.Hold] keeps the picker open until
 * the test calls [answerWith] (also after the activity was built again); [Answer.Now] answers at once;
 * [Answer.Fail] throws [ActivityNotFoundException] as when no picker app exists.
 */
class FakeResultRegistry(private val order: MutableList<String> = mutableListOf()) : ActivityResultRegistry() {
    val requestCodes = mutableListOf<Int>()
    val intents = mutableListOf<Intent>()
    var answer: Answer = Answer.Hold

    sealed interface Answer {
        data object Hold : Answer

        data class Now(val uri: Uri?) : Answer

        data object Fail : Answer
    }

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        order += "launch"
        requestCodes += requestCode
        intents += contract.createIntent(ApplicationProvider.getApplicationContext(), input)
        when (val current = answer) {
            Answer.Hold -> Unit
            is Answer.Now -> answerWith(requestCode, current.uri)
            Answer.Fail -> throw ActivityNotFoundException("no picker")
        }
    }

    /** Answers the launch of [requestCode] with [uri], or as closed when null. */
    fun answerWith(requestCode: Int, uri: Uri?) {
        if (uri != null) {
            dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(uri))
        } else {
            dispatchResult(requestCode, Activity.RESULT_CANCELED, null)
        }
    }
}
