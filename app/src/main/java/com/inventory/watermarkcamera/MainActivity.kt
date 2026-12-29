package com.inventory.watermarkcamera

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.inventory.watermarkcamera.ui.AppDestination
import com.inventory.watermarkcamera.ui.CameraScreen
import com.inventory.watermarkcamera.ui.ProjectDetailScreen
import com.inventory.watermarkcamera.ui.ProjectListScreen
import com.inventory.watermarkcamera.ui.WatermarkViewModel
import com.inventory.watermarkcamera.ui.components.ImportPreviewDialog
import com.inventory.watermarkcamera.ui.theme.InventoryWatermarkTheme

class MainActivity : ComponentActivity() {

    private val viewModel: WatermarkViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
        )
        setContent {
            InventoryWatermarkTheme {
                val context = LocalContext.current
                val destination by viewModel.destination.collectAsState()
                val pendingImport by viewModel.pendingImport.collectAsState()
                val toastMessage by viewModel.toastMessage.collectAsState()

                LaunchedEffect(toastMessage) {
                    toastMessage?.let { msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        viewModel.consumeToast()
                    }
                }

                BackHandler(enabled = destination != AppDestination.ProjectList && pendingImport == null) {
                    viewModel.navigateBack()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (val dest = destination) {
                        AppDestination.ProjectList -> ProjectListScreen(viewModel = viewModel)
                        is AppDestination.ProjectDetail -> ProjectDetailScreen(
                            projectId = dest.projectId,
                            viewModel = viewModel
                        )
                        is AppDestination.Camera -> CameraScreen(
                            viewModel = viewModel,
                            onBack = { viewModel.navigateBack() }
                        )
                    }

                    pendingImport?.let { (projId, bundle) ->
                        ImportPreviewDialog(
                            bundle = bundle,
                            onConfirm = { plans ->
                                viewModel.confirmImportSections(
                                    projectId = projId,
                                    sourceFileName = bundle.fileName,
                                    plans = plans
                                )
                            },
                            onDismiss = { viewModel.dismissPendingImport() }
                        )
                    }
                }
            }
        }
    }
}
