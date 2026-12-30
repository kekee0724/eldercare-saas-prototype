package com.eldercare.robot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eldercare.robot.data.UserFacingError
import com.eldercare.robot.ui.theme.ElderCareTokens

/** 安伴终端：仅手机号登录，机构和长辈由后台预绑定带入；无机构选择与微信入口。 */
@Composable
fun PhoneLoginScreen() {
    val login = sharedLoginViewModel()
    val state by login.ui.collectAsStateWithLifecycle()
    val tokens = ElderCareTokens
    val bound = state.binding?.bound == true

    Scaffold(
        containerColor = tokens.Bg,
        topBar = { LoginTopBar("安伴 · 手机号登录") },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
        ) {
            StepHeader(1, "输入手机号登录", "输入已登记的长辈或家属手机号，系统与所属服务站会自动带入。")
            OutlinedTextField(
                value = state.phone,
                onValueChange = login::setPhone,
                label = { Text("11 位手机号", fontSize = 16.sp) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
                textStyle = MaterialTheme.typography.headlineSmall,
                shape = RoundedCornerShape(tokens.CardRadius),
                singleLine = true,
            )
            if (bound) {
                val b = state.binding!!
                InfoCard("已绑定长辈：${b.elderName} · 演示 · 所属机构：${b.tenantName}（${b.communityLabel}）")
                InfoCard("登录后将直接查看 ${b.elderName} 的健康记录、亲情通话与 AI 语音助手。")
            }
            if (state.errorMessage != null) ErrorCard(state.errorMessage!!, state.errorSource)

            PrimaryButton(
                "获取验证码",
                enabled = !state.loading && state.phone.length == 11 && bound,
            ) { login.sendCode() }

            if (state.smsSent) {
                Spacer(Modifier.height(4.dp))
                InfoCard(
                    "演示验证码：${state.demoCodeHint ?: "246810"}（由真实发码接口返回并写入服务端校验，错码或超次会真实拒绝）",
                    warn = true,
                )
                OutlinedTextField(
                    value = state.code,
                    onValueChange = login::setCode,
                    label = { Text("请输入 6 位验证码", fontSize = 16.sp) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
                    textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 4.sp),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    singleLine = true,
                )
                PrimaryButton(
                    "登录并进入安伴",
                    enabled = !state.loading && state.code.length >= 4 && bound,
                ) { login.loginWithCode() }
                SecondaryButton("重新获取验证码", enabled = !state.loading) { login.sendCode() }
            }

            InfoCard(
                "正式短信通道尚未接通，当前仅演示机构使用真实发码接口返回的演示验证码，不发送真实短信。",
                warn = true,
            )
            Text(
                UserFacingError.SOURCE_REAL + "：绑定机构、长辈档案与验证码校验均由真实后端返回。",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.Muted,
            )
            DemoBoundaryFooter("演示手机号与验证码均为演示数据，仅用于功能展示。")
        }
    }
}
