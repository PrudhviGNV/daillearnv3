package com.diallearn.app

import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlin.random.Random

object ParentGateHelper {

    fun canUseBiometric(activity: FragmentActivity): Boolean {
        val mgr = BiometricManager.from(activity)
        val res = mgr.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        return res == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String = "Parent Verification",
        subtitle: String = "Confirm to access DialLearn controls",
        onSuccess: () -> Unit,
        onCancel: () -> Unit = {}
    ) {
        if (canUseBiometric(activity)) {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onSuccess()
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == BiometricPrompt.ERROR_USER_CANCELED
                        ) {
                            onCancel()
                        } else {
                            showMathGate(activity, title, onSuccess, onCancel)
                        }
                    }
                }
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                .build()
            prompt.authenticate(info)
        } else {
            showMathGate(activity, title, onSuccess, onCancel)
        }
    }

    private fun showMathGate(
        activity: FragmentActivity,
        title: String,
        onSuccess: () -> Unit,
        onCancel: () -> Unit
    ) {
        val a = Random.nextInt(12, 29)
        val b = Random.nextInt(6, 19)
        val answer = a + b
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Enter answer"
        }
        val box = LinearLayout(activity).apply {
            setPadding(48, 24, 48, 8)
            addView(input, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage("Parent check: What is $a + $b ?")
            .setView(box)
            .setCancelable(false)
            .setPositiveButton("Verify") { _, _ ->
                if (input.text.toString().trim() == answer.toString()) {
                    onSuccess()
                } else {
                    Toast.makeText(activity, "Wrong answer", Toast.LENGTH_SHORT).show()
                    onCancel()
                }
            }
            .setNegativeButton("Cancel") { _, _ -> onCancel() }
            .show()
    }
}
