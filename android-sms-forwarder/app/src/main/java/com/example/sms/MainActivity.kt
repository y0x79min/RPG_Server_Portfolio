package com.example.sms

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private lateinit var store: SmsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        store = SmsStore(applicationContext)

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme()
            ) {
                SmsMainScreen(
                    hasPermissions = ::hasRequiredPermissions,
                    startService = { startSmsService() },
                    stopService = { stopSmsService() },
                    scanNow = { scanNow() },
                    loadSnapshot = { store.loadSnapshot() },
                    clearLogs = { store.clearLogs() }
                )
            }
        }
    }

    private fun hasRequiredPermissions(): Boolean {
        val readSms =
            checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

        val receiveSms =
            checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

        val postNotification =
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        return readSms && receiveSms && postNotification
    }

    private fun startSmsService() {
        val intent = Intent(this, SmsForwardService::class.java).apply {
            action = SmsForwardService.ACTION_START
        }

        startForegroundService(intent)
    }

    private fun stopSmsService() {
        val intent = Intent(this, SmsForwardService::class.java).apply {
            action = SmsForwardService.ACTION_STOP
        }

        startService(intent)
    }

    private fun scanNow() {
        val intent = Intent(this, SmsForwardService::class.java).apply {
            action = SmsForwardService.ACTION_SCAN_NOW
        }

        startForegroundService(intent)
    }
}

@Composable
fun SmsMainScreen(
    hasPermissions: () -> Boolean,
    startService: () -> Unit,
    stopService: () -> Unit,
    scanNow: () -> Unit,
    loadSnapshot: () -> SmsStore.Snapshot,
    clearLogs: () -> Unit
) {
    var snapshot by remember { mutableStateOf(loadSnapshot()) }
    var permissionOk by remember { mutableStateOf(hasPermissions()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionOk = hasPermissions()
    }

    LaunchedEffect(Unit) {
        while (true) {
            snapshot = loadSnapshot()
            permissionOk = hasPermissions()
            delay(1000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "SMS 자동 전송",
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (permissionOk) "권한 상태: 정상" else "권한 상태: 권한 필요",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_SMS,
                            Manifest.permission.RECEIVE_SMS,
                            Manifest.permission.POST_NOTIFICATIONS
                        )
                    )
                }
            ) {
                Text("권한 요청")
            }

            Button(onClick = startService) {
                Text("서비스 시작")
            }

            Button(onClick = stopService) {
                Text("중지")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(onClick = scanNow) {
                Text("즉시 스캔")
            }

            Button(onClick = clearLogs) {
                Text("로그 삭제")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        SmsInfoCard(
            title = "상태",
            text = """
                마지막 SMS date: ${snapshot.lastSmsDate}
                마지막 SMS id: ${snapshot.lastSmsId}
                큐 개수: ${snapshot.queue.size}
                처리완료 개수: ${snapshot.processed.size}
            """.trimIndent()
        )

        Spacer(modifier = Modifier.height(12.dp))

        SmsInfoCard(
            title = "큐 목록",
            text = if (snapshot.queue.isEmpty()) {
                "큐 없음"
            } else {
                snapshot.queue.joinToString("\n\n") {
                    """
                    id=${it.id}
                    시도=${it.tryCount}
                    에러=${it.lastError}
                    내용=${it.payload}
                    """.trimIndent()
                }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        SmsInfoCard(
            title = "큐 로그",
            text = snapshot.queueLogs
                .takeLast(80)
                .joinToString("\n")
                .ifBlank { "로그 없음" }
        )

        Spacer(modifier = Modifier.height(12.dp))

        SmsInfoCard(
            title = "처리완료 로그",
            text = snapshot.processedLogs
                .takeLast(80)
                .joinToString("\n")
                .ifBlank { "로그 없음" }
        )
    }
}

@Composable
fun SmsInfoCard(
    title: String,
    text: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}