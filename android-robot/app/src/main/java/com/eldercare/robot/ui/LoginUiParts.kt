package com.eldercare.robot.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eldercare.robot.ui.theme.ElderCareTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginTopBar(title: String, onBack: (() -> Unit)? = null) {
    val tokens = ElderCareTokens
    CenterAlignedTopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回上一步", modifier = Modifier.size(30.dp))
                }
            } else {
                Spacer(Modifier.width(56.dp))
            }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = tokens.Card,
            titleContentColor = tokens.BrandDark,
            navigationIconContentColor = tokens.Brand,
        ),
    )
}

@Composable
fun StepHeader(current: Int, title: String, subtitle: String) {
    val tokens = ElderCareTokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (i in 1..3) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(if (i <= current) tokens.Brand else tokens.Line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("$i", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            if (i < 3) Box(Modifier.height(4.dp).weight(1f).background(if (i < current) tokens.Brand2 else tokens.Line))
        }
    }
    Spacer(Modifier.height(14.dp))
    Text(title, style = MaterialTheme.typography.headlineMedium, color = tokens.Ink)
    Spacer(Modifier.height(6.dp))
    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = tokens.Muted)
}

@Composable
fun InfoCard(text: String, warn: Boolean = false) {
    val tokens = ElderCareTokens
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.CardRadius),
        colors = CardDefaults.cardColors(containerColor = if (warn) tokens.WarnSoft else tokens.Soft),
    ) {
        Text(
            text,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = if (warn) tokens.Warn else tokens.BrandDark,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun ErrorCard(message: String, source: String? = null) {
    val tokens = ElderCareTokens
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.CardRadius),
        border = BorderStroke(1.dp, tokens.Warn),
        colors = CardDefaults.cardColors(containerColor = tokens.WarnSoft),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(message, style = MaterialTheme.typography.bodyLarge, color = tokens.Warn, fontWeight = FontWeight.Bold)
            if (source != null) {
                Spacer(Modifier.height(6.dp))
                Text(source, style = MaterialTheme.typography.labelMedium, color = tokens.Muted)
            }
        }
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val tokens = ElderCareTokens
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp),
        shape = RoundedCornerShape(tokens.ButtonRadius),
        colors = ButtonDefaults.buttonColors(containerColor = tokens.Brand),
    ) {
        Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SecondaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val tokens = ElderCareTokens
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
        shape = RoundedCornerShape(tokens.ButtonRadius),
    ) {
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.BrandDark)
    }
}

@Composable
fun DemoBoundaryFooter(extra: String = "演示数据全部虚构，不含真实个人信息。") {
    val tokens = ElderCareTokens
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = tokens.Brand, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            extra,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.Muted,
            textAlign = TextAlign.Center,
        )
    }
}
