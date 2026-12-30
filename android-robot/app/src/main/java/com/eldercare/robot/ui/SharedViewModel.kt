package com.eldercare.robot.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eldercare.robot.viewmodel.LoginViewModel
import com.eldercare.robot.viewmodel.TenantSelectionViewModel

/** 登录流程各步骤共享同一 Activity 作用域的 ViewModel，避免发码状态在页面间丢失。 */
@Composable
fun sharedLoginViewModel(): LoginViewModel {
    val owner = LocalContext.current.findActivity()
    return viewModel(viewModelStoreOwner = owner)
}

@Composable
fun sharedTenantViewModel(): TenantSelectionViewModel {
    val owner = LocalContext.current.findActivity()
    return viewModel(viewModelStoreOwner = owner)
}

private fun Context.findActivity(): ComponentActivity {
    var current: Context = this
    while (current is ContextWrapper && current !is ComponentActivity) {
        current = current.baseContext
    }
    return current as ComponentActivity
}
