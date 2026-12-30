package com.eldercare.robot.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eldercare.robot.ui.theme.ElderCareTokens
import com.eldercare.robot.viewmodel.TenantSelectionViewModel

@Composable
fun TenantTypeScreen(
    onSelectType: (String, String) -> Unit,
    viewModel: TenantSelectionViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val tokens = ElderCareTokens

    Scaffold(
        containerColor = tokens.Bg,
        topBar = { LoginTopBar("选择服务类型") },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
        ) {
            StepHeader(1, "您在哪里接受服务？", "请选择服务机构类型，下一步再选具体社区或机构。")
            InfoCard("服务类型与机构列表来自公开只读接口，仅展示演示机构，不显示真实租户信息。")
            if (state.loading && state.types.isEmpty()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = tokens.Brand, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("正在读取服务类型…", style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (state.errorMessage != null) {
                ErrorCard(state.errorMessage!!)
                SecondaryButton("重新加载") { viewModel.reload() }
            }
            state.types.forEach { type ->
                val icon: ImageVector = when (type.code) {
                    "COMMUNITY_STATION" -> Icons.Default.Apartment
                    "CARE_FACILITY" -> Icons.Default.LocalHospital
                    else -> Icons.Default.Home
                }
                Card(
                    onClick = { onSelectType(type.code, type.name) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp),
                    shape = RoundedCornerShape(tokens.CardRadius),
                    border = BorderStroke(1.dp, tokens.Line),
                    colors = CardDefaults.cardColors(containerColor = tokens.Card),
                ) {
                    Row(Modifier.padding(tokens.CardPadding), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(56.dp).background(tokens.Soft, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, contentDescription = null, tint = tokens.Brand, modifier = Modifier.size(32.dp))
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(type.name, style = MaterialTheme.typography.titleLarge, color = tokens.Ink)
                            Spacer(Modifier.height(4.dp))
                            Text(type.description, style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = tokens.Muted, modifier = Modifier.size(28.dp))
                    }
                }
            }
            DemoBoundaryFooter("演示机构数据全部虚构；真实机构开通需平台管理员审核。")
        }
    }
}
