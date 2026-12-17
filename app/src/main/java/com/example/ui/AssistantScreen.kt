package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.voice.VoiceInputManager
import kotlinx.coroutines.launch

@Composable
fun AssistantScreen(
    viewModel: AssistantViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val quickTaskText by viewModel.quickTaskText.collectAsStateWithLifecycle()
    val taskFilter by viewModel.taskFilter.collectAsStateWithLifecycle()
    val responseState by viewModel.responseState.collectAsStateWithLifecycle()

    var isListening by remember { mutableStateOf(false) }

    val speechUnavailableMsg = if (language == AppLanguage.BENGALI) {
        stringResource(R.string.speech_unavailable_bn)
    } else {
        stringResource(R.string.speech_unavailable_en)
    }
    val micPermissionDeniedMsg = if (language == AppLanguage.BENGALI) {
        stringResource(R.string.mic_permission_denied_bn)
    } else {
        stringResource(R.string.mic_permission_denied_en)
    }
    val copiedMsg = if (language == AppLanguage.BENGALI) {
        stringResource(R.string.copied_toast_bn)
    } else {
        stringResource(R.string.copied_toast_en)
    }

    val voiceManager = remember(context) {
        VoiceInputManager(
            context = context,
            onListeningChanged = { listening -> isListening = listening },
            onPartialResult = { partial -> viewModel.onInputChange(partial) },
            onFinalResult = { finalText ->
                viewModel.onInputChange(finalText)
                viewModel.submitCommand(finalText)
            },
            onError = { errorCode ->
                if (errorCode != SpeechRecognizer.ERROR_NO_MATCH &&
                    errorCode != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                ) {
                    viewModel.showVoiceError(speechUnavailableMsg)
                }
            }
        )
    }

    DisposableEffect(voiceManager) {
        onDispose { voiceManager.destroy() }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (voiceManager.isAvailable()) {
                voiceManager.startListening(language)
            } else {
                viewModel.showVoiceError(speechUnavailableMsg)
            }
        } else {
            viewModel.showVoiceError(micPermissionDeniedMsg)
        }
    }

    val onMicClicked: () -> Unit = {
        focusManager.clearFocus()
        if (isListening) {
            voiceManager.stopListening()
        } else {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            if (hasPermission) {
                if (voiceManager.isAvailable()) {
                    voiceManager.startListening(language)
                } else {
                    viewModel.showVoiceError(speechUnavailableMsg)
                }
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val filteredTasks = remember(tasks, taskFilter) {
        when (taskFilter) {
            TaskFilter.ALL -> tasks
            TaskFilter.ACTIVE -> tasks.filter { !it.isCompleted }
            TaskFilter.DONE -> tasks.filter { it.isCompleted }
        }
    }
    val activeCount = remember(tasks) { tasks.count { !it.isCompleted } }
    val hasCompleted = remember(tasks) { tasks.any { it.isCompleted } }

    val quickSuggestions = remember(language) {
        if (language == AppLanguage.BENGALI) {
            listOf(
                "নতুন ড্রেসের জন্য একটা ফেসবুক ক্যাপশন লিখে দাও",
                "বিকাল ৫টায় সাপ্লায়ারকে কল করার কাজ যোগ করো",
                "ক্লায়েন্টকে পাঠানোর জন্য একটি সুন্দর মেসেজ লিখো"
            )
        } else {
            listOf(
                "Write a Facebook caption for a new dress",
                "Add a task to call my supplier at 5 PM",
                "Draft a polite message to confirm an order"
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Editorial Banner & Language Header
                item(key = "header") {
                    HeroHeaderCard(
                        language = language,
                        onSelectLanguage = { viewModel.setLanguage(it) }
                    )
                }

                // 2. Bilingual Text + Voice Command Input Card
                item(key = "command_card") {
                    CommandInputCard(
                        inputText = inputText,
                        onInputChange = viewModel::onInputChange,
                        language = language,
                        isListening = isListening,
                        isLoading = responseState is AssistantResponseState.Loading,
                        onMicClick = onMicClicked,
                        onSendClick = {
                            focusManager.clearFocus()
                            viewModel.submitCommand()
                        }
                    )
                }

                // 3. Quick Bilingual Suggestion Chips
                item(key = "suggestions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickSuggestions.forEachIndexed { index, prompt ->
                            SuggestionChip(
                                onClick = {
                                    focusManager.clearFocus()
                                    viewModel.submitCommand(prompt)
                                },
                                label = {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    labelColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.testTag("suggestion_chip_$index")
                            )
                        }
                    }
                }

                // 4. AI Response Card (Animated)
                item(key = "ai_response") {
                    AnimatedVisibility(
                        visible = responseState != AssistantResponseState.Idle,
                        enter = fadeIn(tween(220)) + expandVertically(tween(240)),
                        exit = fadeOut(tween(180)) + shrinkVertically(tween(200))
                    ) {
                        AssistantResponseCard(
                            state = responseState,
                            language = language,
                            onCopyReply = { text ->
                                clipboardManager.setText(AnnotatedString(text))
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(copiedMsg)
                                }
                            },
                            onDismiss = viewModel::dismissResponse
                        )
                    }
                }

                // 5. To-Do List Header, Quick Add & Filter Row
                item(key = "todo_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = if (language == AppLanguage.BENGALI) {
                                    stringResource(R.string.todo_section_title_bn)
                                } else {
                                    stringResource(R.string.todo_section_title_en)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = if (language == AppLanguage.BENGALI) {
                                        "$activeCount বাকি"
                                    } else {
                                        "$activeCount active"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Compact manual quick-add bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = quickTaskText,
                                onValueChange = viewModel::onQuickTaskTextChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_add_input"),
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = if (language == AppLanguage.BENGALI) {
                                            stringResource(R.string.quick_add_placeholder_bn)
                                        } else {
                                            stringResource(R.string.quick_add_placeholder_en)
                                        },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        focusManager.clearFocus()
                                        viewModel.addManualTask()
                                    }
                                )
                            )
                            FilledIconButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    viewModel.addManualTask()
                                },
                                enabled = quickTaskText.isNotBlank(),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("quick_add_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.add_task_cd),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        TaskFilterRow(
                            selectedFilter = taskFilter,
                            onSelectFilter = viewModel::setTaskFilter,
                            language = language,
                            hasCompleted = hasCompleted,
                            onClearCompleted = viewModel::clearCompleted
                        )
                    }
                }

                // 6. Task Items or Empty State
                if (filteredTasks.isEmpty()) {
                    item(key = "empty_tasks") {
                        EmptyTasksCard(language = language)
                    }
                } else {
                    items(
                        items = filteredTasks,
                        key = { it.id }
                    ) { task ->
                        TaskItemCard(
                            task = task,
                            onToggle = { viewModel.toggleTask(task) },
                            onDelete = { viewModel.deleteTask(task) }
                        )
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun HeroHeaderCard(
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primary,
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_assistant_banner),
                contentDescription = stringResource(R.string.banner_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEC074532),
                                Color(0xC40C664A),
                                Color(0x880C664A)
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = if (language == AppLanguage.BENGALI) {
                            stringResource(R.string.assistant_subtitle_bn)
                        } else {
                            stringResource(R.string.assistant_subtitle_en)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                LanguageTogglePill(
                    selected = language,
                    onSelect = onSelectLanguage
                )
            }
        }
    }
}

@Composable
private fun LanguageTogglePill(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppLanguage.entries.forEach { lang ->
                val isSelected = selected == lang
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) Color.White else Color.Transparent,
                    animationSpec = tween(180),
                    label = "langBg"
                )
                val textColor = if (isSelected) Color(0xFF0C664A) else Color.White
                Box(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(bgColor)
                        .clickable { onSelect(lang) }
                        .padding(horizontal = 12.dp)
                        .testTag("lang_toggle_${lang.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (lang == AppLanguage.ENGLISH) "EN" else "বাংলা",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
private fun CommandInputCard(
    inputText: String,
    onInputChange: (String) -> Unit,
    language: AppLanguage,
    isListening: Boolean,
    isLoading: Boolean,
    onMicClick: () -> Unit,
    onSendClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "micScale"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = BorderStroke(
            width = if (isListening) 1.5.dp else 1.dp,
            color = if (isListening) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = onInputChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("command_input_field"),
                minLines = 2,
                maxLines = 4,
                placeholder = {
                    Text(
                        text = if (isListening) {
                            if (language == AppLanguage.BENGALI) {
                                stringResource(R.string.listening_bn)
                            } else {
                                stringResource(R.string.listening_en)
                            }
                        } else {
                            if (language == AppLanguage.BENGALI) {
                                stringResource(R.string.input_placeholder_bn)
                            } else {
                                stringResource(R.string.input_placeholder_en)
                            }
                        },
                        style = MaterialTheme.typography.bodyLarge
                    )
                },
                trailingIcon = {
                    if (inputText.isNotEmpty()) {
                        IconButton(onClick = { onInputChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.clear_input_cd),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.45f)
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSendClick() })
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledIconButton(
                        onClick = onMicClick,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isListening) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = if (isListening) {
                                MaterialTheme.colorScheme.onSecondary
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        ),
                        modifier = Modifier
                            .scale(if (isListening) pulseScale else 1f)
                            .testTag("mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (isListening) {
                                stringResource(R.string.stop_mic_button_cd)
                            } else {
                                stringResource(R.string.mic_button_cd)
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    if (isListening) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (language == AppLanguage.BENGALI) {
                                    stringResource(R.string.listening_bn)
                                } else {
                                    stringResource(R.string.listening_en)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    } else {
                        Text(
                            text = if (language == AppLanguage.BENGALI) {
                                "বাংলা / English ভয়েস"
                            } else {
                                "Voice (EN / বাংলা)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = if (inputText.isNotBlank() && !isLoading) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    IconButton(
                        onClick = onSendClick,
                        enabled = inputText.isNotBlank() && !isLoading,
                        modifier = Modifier.testTag("send_command_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.send_command_cd),
                            tint = if (inputText.isNotBlank() && !isLoading) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTasksCard(language: AppLanguage) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_tasks_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Checklist,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = if (language == AppLanguage.BENGALI) {
                    stringResource(R.string.empty_tasks_title_bn)
                } else {
                    stringResource(R.string.empty_tasks_title_en)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (language == AppLanguage.BENGALI) {
                    stringResource(R.string.empty_tasks_hint_bn)
                } else {
                    stringResource(R.string.empty_tasks_hint_en)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
