package com.eldercare.robot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eldercare.robot.data.TenantItemDto
import com.eldercare.robot.data.UserFacingError
import com.eldercare.robot.ui.theme.ElderCareTokens

@Composable
fun SmsCodeScreen(
    tenantId: String,
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    onDisabled: (String) -> Unit,
) {
    val login = sharedLoginViewModel()
    val selection = sharedTenantViewModel()
    val state by login.ui.collectAsStateWithLifecycle()
    val selectionState by selection.ui.collectAsStateWithLifecycle()
    val tenant = selectionState.tenants.firstOrNull { it.tenantId == tenantId }
        ?: TenantItemDto(tenantId = tenantId)
    val tokens = ElderCareTokens

    LaunchedEffect(state.signedIn) { if (state.signedIn != null) onSignedIn() }
    LaunchedEffect(state.errorMessage) {
        if (state.errorMessage?.contains("暂时停止服务") == true) {
            onDisabled(state.errorMessage!!)
        }
    }

    Scaffold(
        containerColor = tokens.Bg,
        topBar = { LoginTopBar("输入验证码", onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
        ) {
            StepHeader(3, "输入 6 位验证码", "请输入发码接口返回的演示验证码，完成机构绑定登录。")
            InfoCard("机构：${tenant.displayName}（${tenant.tenantTypeName}）· 所属片区：${tenant.communityLabel}")
            InfoCard(
                "演示验证码：${state.demoCodeHint ?: "246810"}（由发码接口返回；仅演示机构可用，生产短信服务商未接入，错码或超次会真实拒绝）",
                warn = true,
            )
            OutlinedTextField(
                value = state.code,
                onValueChange = login::setCode,
                label = { Text("请输入验证码", fontSize = 16.sp) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 4.sp),
                shape = RoundedCornerShape(tokens.CardRadius),
                singleLine = true,
            )
            if (state.errorMessage != null) ErrorCard(state.errorMessage!!, state.errorSource)
            PrimaryButton("登录并进入${tenant.displayName}", enabled = !state.loading && state.code.length >= 4) {
                login.loginWithCode(tenant)
            }
            SecondaryButton("重新获取验证码") { login.sendCode(tenant) }
            Text(
                UserFacingError.SOURCE_REAL + "：登录结果、租户与角色均由真实后端返回。",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.Muted,
            )
            DemoBoundaryFooter("演示验证码仅用于本演示环境，生产需接入短信服务商。")
        }
    }
}
