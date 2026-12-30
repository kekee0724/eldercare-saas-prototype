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
            InfoCard("微信登录尚未接通：这里仅演示绑定流程，不冒充已接通微信登录；需机构完成微信开放平台资质与审核后开放。", warn = true)
            Text("演示绑定流程", style = MaterialTheme.typography.titleLarge, color = tokens.Ink)
            InfoCard("第一步：已选择机构 ${tenant.displayName}（${tenant.communityLabel}）")
            InfoCard("第二步：用演示手机号与验证码确认本机构身份（演示码 ${tenant.demoCode ?: "246810"}，仅演示机构可用）")
            InfoCard("第三步：预览预留的微信绑定信息，不签发真实登录令牌、不获取真实微信身份")
            if (state.errorMessage != null) ErrorCard(state.errorMessage!!, state.errorSource)

            if (preview != null) {
                InfoCard("绑定预览（仅演示）：${preview.notice}")
                InfoCard("已确认：演示绑定未接通，不签发登录令牌，无真实微信授权。", warn = true)
            } else {
                PrimaryButton("用演示验证码预览绑定", enabled = !state.loading) {
                    login.wechatDemoBind(tenant)
                }
            }
            SecondaryButton("返回手机号登录") { onGoPhoneLogin() }
            Text(
                UserFacingError.SOURCE_PREVIEW + "；与网页端、助老机器人共用同一机构与流程口径。",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.Muted,
            )
            DemoBoundaryFooter("未调用微信开放平台，未读取任何微信账号信息。")
        }
    }
}
