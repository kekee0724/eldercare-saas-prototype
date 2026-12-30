package com.eldercare.robot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
fun WechatDemoScreen(
    tenantId: String,
    onBack: () -> Unit,
    onGoPhoneLogin: () -> Unit,
) {
    val login = sharedLoginViewModel()
    val selection = sharedTenantViewModel()
    val state by login.ui.collectAsStateWithLifecycle()
    val selectionState by selection.ui.collectAsStateWithLifecycle()
    val tenant = selectionState.tenants.firstOrNull { it.tenantId == tenantId }
        ?: TenantItemDto(tenantId = tenantId)
    val preview = state.wechatPreview
    val tokens = ElderCareTokens

    Scaffold(
        containerColor = tokens.Bg,
        topBar = { LoginTopBar("微信登录 · 演示绑定流程", onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
        ) {
            InfoCard("微信登录尚未接通：真实 OAuth 需要微信开放平台资质、创建应用并通过 AppID 审核。这里仅演示绑定流程，不冒充已接通微信登录。", warn = true)
            Text("演示绑定流程", style = MaterialTheme.typography.titleLarge, color = tokens.Ink)
            InfoCard("第一步：已选择机构 ${tenant.displayName}（${tenant.tenantId}）")
            InfoCard("第二步：用演示手机号与验证码确认本机构身份")
            InfoCard("第三步：预览预留的微信绑定字段，不签发真实登录令牌、不获取真实微信身份")
            if (state.errorMessage != null) ErrorCard(state.errorMessage!!, state.errorSource)

            if (preview != null) {
                InfoCard("绑定预览（仅演示）：${preview.notice}")
                InfoCard("预留字段：wechat_openid = ${preview.wechatOpenid}\nwechat_unionid = ${preview.wechatUnionid}")
                InfoCard("已确认：connected = false，demoOnly = true，无真实微信授权。", warn = true)
            } else {
                PrimaryButton("用演示验证码预览绑定", enabled = !state.loading) {
                    login.wechatDemoBind(tenant)
                }
            }
            SecondaryButton("返回手机号登录") { onGoPhoneLogin() }
            Text(
                UserFacingError.SOURCE_PREVIEW + "；后端已预留 wechat_openid、wechat_unionid 字段与绑定接口骨架。",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.Muted,
            )
            DemoBoundaryFooter("未调用微信开放平台，未读取任何微信账号信息。")
        }
    }
}
