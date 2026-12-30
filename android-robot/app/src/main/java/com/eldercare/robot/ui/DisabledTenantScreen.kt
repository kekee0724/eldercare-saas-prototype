package com.eldercare.robot.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eldercare.robot.data.UserFacingError
import com.eldercare.robot.ui.theme.ElderCareTokens

@Composable
fun DisabledTenantScreen(
    tenantName: String,
    onChooseAgain: () -> Unit,
) {
    val tokens = ElderCareTokens
    Scaffold(
        containerColor = tokens.Bg,
        topBar = { LoginTopBar("服务站暂停服务") },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(20.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.CardRadius),
                colors = CardDefaults.cardColors(containerColor = tokens.WarnSoft),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = tokens.Warn, modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "这个服务站暂时停止服务了，请联系社区工作人员",
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.Warn,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "机构：$tenantName",
                        style = MaterialTheme.typography.bodyLarge,
                        color = tokens.Ink,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "已停止的机构不能查看记录。您可以重新选择其他正在服务的机构。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.Muted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            InfoCard(UserFacingError.SOURCE_REAL + "，未显示任何技术细节。")
            Spacer(Modifier.height(8.dp))
            PrimaryButton("重新选择机构") { onChooseAgain() }
            DemoBoundaryFooter("提示文案面向老人展示，不含地址、端口或技术栈信息。")
        }
    }
}
