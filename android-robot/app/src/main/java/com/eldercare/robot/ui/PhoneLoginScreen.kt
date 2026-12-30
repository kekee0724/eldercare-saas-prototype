package com.eldercare.robot.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eldercare.robot.data.UserFacingError
import com.eldercare.robot.ui.theme.ElderCareTokens

private fun lastKnownLocation(context: Context): Pair<Double, Double>? {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
    for (provider in providers) {
        try {
            val loc = manager.getLastKnownLocation(provider) ?: continue
            return loc.latitude to loc.longitude
        } catch (_: SecurityException) {
            continue
        }
    }
    return null
}

/** 安伴终端：统一先手机号+验证码身份验证，再选机构（默认最近机构、显示距离、可切换）。 */
@Composable
fun PhoneLoginScreen(onBack: () -> Unit = {}) {
    val login = sharedLoginViewModel()
    val state by login.ui.collectAsStateWithLifecycle()
    val tokens = ElderCareTokens
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val loc = lastKnownLocation(context)
            if (loc != null) login.setDeviceLocation(loc.first, loc.second) else login.useDemoLocation()
        } else {
            login.useDemoLocation()
        }
    }
    LaunchedEffect(Unit) {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
            == PackageManager.PERMISSION_GRANTED) {
            val loc = lastKnownLocation(context)
            if (loc != null) login.setDeviceLocation(loc.first, loc.second) else login.useDemoLocation()
        } else {
            permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    Scaffold(
        containerColor = tokens.Bg,
        topBar = { LoginTopBar("安伴 · 手机号登录", onBack = onBack) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.ScreenPadding, vertical = tokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.SectionGap),
        ) {
            InfoCard("${state.locationNote} · 机构距离按参考位置计算")
            if (state.errorMessage != null) ErrorCard(state.errorMessage!!, state.errorSource)

            if (state.step == 1) {
                StepHeader(
                    1,
                    "第 1 步：手机号身份验证",
                    "先输入手机号并验证验证码；未验证前不展示机构列表，也不能先选机构。",
                )
                OutlinedTextField(
                    value = state.phone,
                    onValueChange = login::setPhone,
                    label = { Text("11 位手机号", fontSize = 16.sp) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
                    textStyle = MaterialTheme.typography.headlineSmall,
                    shape = RoundedCornerShape(tokens.CardRadius),
                    singleLine = true,
                )
                PrimaryButton(
                    "获取验证码",
                    enabled = !state.loading && state.phone.length == 11,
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
                        "验证手机号并进入选机构",
                        enabled = !state.loading && state.code.length >= 4,
                    ) { login.verifyPhoneCode() }
                    SecondaryButton("重新获取验证码", enabled = !state.loading) { login.sendCode() }
                }
            } else {
                val b = state.binding
                StepHeader(
                    2,
                    "第 2 步：选择所属机构",
                    "手机号已验证${state.maskedPhone?.let { " · $it" } ?: ""} · 默认最近机构（最近使用优先、距离兜底），可切换机构。",
                )
                if (b != null && b.bound) {
                    val selectedTenant = state.selectedTenantId ?: b.tenantId
                    val defaultName = b.tenants.firstOrNull { it.tenantId == selectedTenant }?.tenantName ?: b.tenantName.orEmpty()
                    InfoCard("已绑定长辈：${b.elderName} · 演示")
                    Text("已绑定 ${b.tenants.size} 家机构 · 默认 $defaultName", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    b.tenants.forEach { item ->
                        val active = item.tenantId == selectedTenant
                        OutlinedButton(
                            onClick = { login.selectTenant(item.tenantId) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp),
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) tokens.Brand else tokens.Line),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (active) tokens.Soft else tokens.Card,
                                contentColor = tokens.Ink,
                            ),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${item.tenantName}${if (item.lastUsed) " · 上次机构" else ""}"
                                        + "${if (item.nearestTenant) " · 距离最近" else ""}",
                                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
                                    fontSize = 18.sp,
                                )
                                Text("${item.communityLabel} · ${item.tenantTypeName}", fontSize = 14.sp, color = tokens.Muted)
                                Text(
                                    item.selectionHint
                                        ?: item.distanceKm?.let { "距您 $it km" }
                                        ?: "距离待补充",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.Brand,
                                )
                            }
                        }
                    }
                    InfoCard("登录后将查看 ${b.elderName} 在所选机构的健康记录、亲情通话与 AI 语音助手。")
                    PrimaryButton(
                        "进入安伴",
                        enabled = !state.loading && !selectedTenant.isNullOrBlank(),
                    ) { login.loginWithCode() }
                }
                SecondaryButton("返回重输手机号", enabled = !state.loading) { login.backToPhoneStep() }
            }

            InfoCard(
                "正式短信通道尚未接通，当前仅演示机构使用真实发码接口返回的演示验证码，不发送真实短信。",
                warn = true,
            )
            Text(
                UserFacingError.SOURCE_REAL + "：手机号验证、绑定机构、长辈档案与距离均由真实后端返回。",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.Muted,
            )
            DemoBoundaryFooter("手机号与验证码仅用于功能展示。")
        }
    }
}
