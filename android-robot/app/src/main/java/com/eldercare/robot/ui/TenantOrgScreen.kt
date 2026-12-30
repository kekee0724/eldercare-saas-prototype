package com.eldercare.robot.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eldercare.robot.data.TenantItemDto
import com.eldercare.robot.ui.theme.ElderCareTokens
import com.eldercare.robot.viewmodel.TenantSelectionViewModel

@Composable
fun TenantOrgScreen(
    typeCode: String,
    typeName: String,
    onBack: () -> Unit,
    onSelectOrg: (TenantItemDto) -> Unit,
    onDisabledOrg: (TenantItemDto) -> Unit,
    viewModel: TenantSelectionViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val tokens = ElderCareTokens
    val items = state.tenants.filter { it.tenantType == typeCode }

    Scaffold(
        containerColor = tokens.Bg,
        topBar = { LoginTopBar("选择具体机构", onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
        ) {
            StepHeader(2, "选择$typeName", "下面是该类型的演示机构，请选择您所属机构或社区。")
            InfoCard("机构状态、租户标识与演示标记均来自公开只读接口；停用机构暂不能登录。")

            if (state.errorMessage != null) {
                ErrorCard(state.errorMessage!!)
                SecondaryButton("重新加载") { viewModel.reload() }
            }
            if (!state.loading && items.isEmpty()) {
                InfoCard("该类型暂未开放演示机构，请返回选择其他类型。", warn = true)
            }
            items.forEach { org ->
                val disabled = org.status != "ACTIVE"
                Card(
                    onClick = { if (disabled) onDisabledOrg(org) else onSelectOrg(org) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 128.dp),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    border = BorderStroke(1.dp, if (disabled) tokens.Warn else tokens.Line),
                    colors = CardDefaults.cardColors(
                        containerColor = if (disabled) tokens.WarnSoft else tokens.Card,
                    ),
                ) {
                    Column(Modifier.padding(tokens.CardPadding)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                org.displayName,
                                style = MaterialTheme.typography.titleLarge,
                                color = if (disabled) tokens.Warn else tokens.Ink,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (disabled) "已停用" else "可登录",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (disabled) tokens.Warn else tokens.Brand,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("所属社区/院区：${org.communityLabel}", style = MaterialTheme.typography.bodyMedium, color = tokens.Ink)
                        Spacer(Modifier.height(4.dp))
                        Text("租户标识：${org.tenantId}", style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (org.isDemo) "演示机构 · 演示数据全部虚构" else "正式机构",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (org.isDemo) tokens.BrandDark else tokens.Muted,
                        )
                    }
                }
            }
            DemoBoundaryFooter("切换机构会清除本机缓存并要求重新登录。")
        }
    }
}
