package com.eldercare.robot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material3.Icon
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
import com.eldercare.robot.ui.theme.ElderCareTokens

@Composable
fun PhoneLoginScreen(
    tenantId: String,
    onBack: () -> Unit,
    onCodeSent: () -> Unit,
    onOpenWechat: () -> Unit,
) {
    val login = sharedLoginViewModel()
    val selection = sharedTenantViewModel()
    val state by login.ui.collectAsStateWithLifecycle()
    val selectionState by selection.ui.collectAsStateWithLifecycle()
    val tenant = selectionState.tenants.firstOrNull { it.tenantId == tenantId }
        ?: TenantItemDto(tenantId = tenantId)
    val tokens = ElderCareTokens

    LaunchedEffect(tenantId) { login.initTenant(tenant) }
    LaunchedEffect(state.smsSent) { if (state.smsSent) onCodeSent() }

    Scaffold(
        containerColor = tokens.Bg,
        topBar = { LoginTopBar("手机号登录", onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
        ) {
            StepHeader(3, "输入手机号", "选择${tenant.displayName}后，用演示手机号获取验证码登录。")
            InfoCard("登录会绑定您所选的机构。演示验证码固定为 ${tenant.demoCode ?: "246810"}，由发码接口返回，仅演示机构可用。")
            InfoCard("生产环境需接入短信服务商下发真实验证码；当前仅演示机构可用固定演示码 ${tenant.demoCode ?: "246810"}。", warn = true)

            OutlinedTextField(
                value = state.phone,
                onValueChange = login::setPhone,
                label = { Text("演示手机号", fontSize = 16.sp) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = RoundedCornerShape(tokens.CardRadius),
                singleLine = true,
            )
            if (state.errorMessage != null) ErrorCard(state.errorMessage!!, state.errorSource)

            PrimaryButton("获取验证码", enabled = !state.loading && state.phone.length >= 11) {
                login.sendCode(tenant)
            }
            Spacer(Modifier.height(4.dp))
            androidx.compose.material3.OutlinedButton(
                onClick = onOpenWechat,
                modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                shape = RoundedCornerShape(tokens.ButtonRadius),
            ) {
                Icon(Icons.Default.ChatBubbleOutline, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("微信登录（演示绑定流程）", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = tokens.BrandDark)
            }
            Text(
                "微信登录尚未接通，入口仅演示绑定流程，不会冒充已登录。",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.Muted,
            )
            DemoBoundaryFooter("演示手机号与验证码均为虚构，仅用于功能展示。")
        }
    }
}
