package top.yogiczy.mytv.tv.ui.screens.iptvsource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Upload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.tv.ui.material.Drawer
import top.yogiczy.mytv.tv.ui.material.DrawerPosition
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.screens.components.Qrcode
import top.yogiczy.mytv.tv.ui.theme.MyTVTheme
import top.yogiczy.mytv.tv.ui.tooling.PreviewWithLayoutGrids
import top.yogiczy.mytv.tv.ui.utils.Configs
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus
import top.yogiczy.mytv.tv.utlis.HttpServer
import java.io.File

/**
 * 自定义直播源管理界面（参考酷9「列表订阅 · 网络订阅」排版）：
 * 左侧「扫码输入」二维码 + 地址；右侧「网络订阅」标题 + 列表，每行 =「✓ 名称」圆角按钮 + 复制 / 删除 / 上移；
 * 底部为标签式按钮「网络订阅 | 粘贴添加 | 手动添加」。
 * 支持「单线 / 多线」选择模式：单线仅一个直播源在线；多线可同时勾选多个直播源，频道自动合并线路。
 */
@Composable
fun IptvSourceScreen(
    modifier: Modifier = Modifier,
    iptvSourceListProvider: () -> IptvSourceList = { IptvSourceList() },
    onIptvSourceListChanged: (IptvSourceList) -> Unit = {},
    onClose: () -> Unit = {},
) {
    val iptvSourceList = iptvSourceListProvider()
    val clipboardManager = LocalClipboardManager.current
    val serverUrl = HttpServer.serverUrl

    var form by remember { mutableStateOf<IptvSourceForm?>(null) }
    var multiLine by remember { mutableStateOf(Configs.iptvMultiLineMode) }

    fun applyList(newList: IptvSourceList, preferredActiveUrl: String? = null) {
        val normalized = if (multiLine) newList else singleModeList(newList, preferredActiveUrl)
        onIptvSourceListChanged(normalized)
    }

    Drawer(
        position = DrawerPosition.Bottom,
        onDismissRequest = onClose,
    ) {
        val currentForm = form
        if (currentForm == null) {
            IptvSourceMainPanel(
                modifier = modifier.fillMaxWidth(),
                iptvSourceList = iptvSourceList,
                multiLine = multiLine,
                serverUrl = serverUrl,
                onCopyServerUrl = {
                    clipboardManager.setText(AnnotatedString(serverUrl))
                    Snackbar.show("已复制添加页地址：$serverUrl")
                },
                onPasteAdd = {
                    form = buildFormFromClipboard(
                        clipboardText = clipboardManager.getText()?.text.orEmpty(),
                        list = iptvSourceList,
                    )
                },
                onManualAdd = {
                    form = IptvSourceForm(
                        editIndex = null,
                        name = defaultSourceName(iptvSourceList),
                        address = "",
                    )
                },
                onEdit = { index, source ->
                    form = IptvSourceForm(
                        editIndex = index,
                        name = source.name,
                        address = source.url,
                    )
                },
                onToggle = { index, source ->
                    val label = source.name.ifBlank { "未命名" }
                    if (multiLine) {
                        val updated = iptvSourceList.toMutableList()
                        val toggled = source.copy(enabled = !source.enabled)
                        updated[index] = toggled
                        onIptvSourceListChanged(IptvSourceList(updated))
                        Snackbar.show(if (toggled.enabled) "已选中直播源：$label" else "已取消选中：$label")
                    } else {
                        if (source.enabled) {
                            Snackbar.show("当前已选中：$label")
                        } else {
                            applyList(
                                IptvSourceList(iptvSourceList.map {
                                    it.copy(enabled = it.url == source.url && it.isLocal == source.isLocal)
                                })
                            )
                            Snackbar.show("已切换直播源：$label")
                        }
                    }
                },
                onSetMultiLine = { target ->
                    if (target != multiLine) {
                        multiLine = target
                        Configs.iptvMultiLineMode = target
                        if (!target) {
                            applyList(IptvSourceList(iptvSourceList))
                        }
                        Snackbar.show(
                            if (target) "已切换为多线模式：可同时选中多个直播源在线"
                            else "已切换为单线模式：仅一个直播源在线"
                        )
                    }
                },
                onCopy = { source ->
                    clipboardManager.setText(AnnotatedString(source.url))
                    Snackbar.show("已复制直播源地址：${source.name.ifBlank { "未命名" }}")
                },
                onDelete = { index, source ->
                    val updated = iptvSourceList.toMutableList()
                    updated.removeAt(index)
                    applyList(IptvSourceList(updated))
                    Snackbar.show("已删除直播源：${source.name.ifBlank { "未命名" }}")
                },
                onMoveUp = { index ->
                    if (index > 0) {
                        val moved = iptvSourceList.toMutableList()
                        val item = moved.removeAt(index)
                        moved.add(index - 1, item)
                        applyList(IptvSourceList(moved))
                    }
                },
            )
        } else {
            IptvSourceFormPanel(
                modifier = modifier.fillMaxWidth(),
                form = currentForm,
                onFormChange = { form = it },
                onCancel = { form = null },
                onSave = {
                    when (val result = saveSourceForm(currentForm, iptvSourceList)) {
                        is FormSaveResult.Error -> Snackbar.show(result.message, type = SnackbarType.ERROR)
                        is FormSaveResult.Success -> {
                            val newList = result.newList
                            val editIndex = currentForm.editIndex
                            val savedUrl = when {
                                editIndex == null -> newList.lastOrNull()?.url
                                editIndex in newList.indices -> newList[editIndex].url
                                else -> null
                            }
                            val preferred = when {
                                editIndex == null -> savedUrl
                                iptvSourceList.getOrNull(editIndex)?.enabled == true -> savedUrl
                                else -> newList.firstOrNull { it.enabled }?.url
                            }
                            applyList(newList, preferred)
                            form = null
                            Snackbar.show(result.message)
                        }
                    }
                },
            )
        }
    }
}

/**
 * 直播源列表主界面
 */
@Composable
private fun IptvSourceMainPanel(
    modifier: Modifier = Modifier,
    iptvSourceList: IptvSourceList,
    multiLine: Boolean,
    serverUrl: String,
    onCopyServerUrl: () -> Unit,
    onPasteAdd: () -> Unit,
    onManualAdd: () -> Unit,
    onEdit: (Int, IptvSource) -> Unit,
    onToggle: (Int, IptvSource) -> Unit,
    onSetMultiLine: (Boolean) -> Unit,
    onCopy: (IptvSource) -> Unit,
    onDelete: (Int, IptvSource) -> Unit,
    onMoveUp: (Int) -> Unit,
) {
    val selectedCount = iptvSourceList.count { it.enabled && it.url.isNotBlank() }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(340.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // 左侧：扫码输入（二维码 + 添加页地址）
            IptvSourceScanPanel(
                modifier = Modifier.width(230.dp).fillMaxHeight(),
                serverUrl = serverUrl,
                requestInitialFocus = iptvSourceList.isEmpty(),
                onSelect = onCopyServerUrl,
            )

            // 右侧：标题 + 单线/多线切换 + 直播源列表
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "网络订阅",
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.Center)
                            .padding(top = 2.dp),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                    Row(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IptvSourceModeChip(
                            text = "单线",
                            selected = !multiLine,
                            onClick = { onSetMultiLine(false) },
                        )
                        IptvSourceModeChip(
                            text = "多线",
                            selected = multiLine,
                            onClick = { onSetMultiLine(true) },
                        )
                    }
                }
                Text(
                    text = if (iptvSourceList.isEmpty()) {
                        "点击「粘贴添加」或「手动添加」新增订阅，左侧二维码可用手机扫码添加"
                    } else if (multiLine) {
                        "多线模式 · 在线 $selectedCount / 共 ${iptvSourceList.size} 个 · 可同时选中多个，频道自动合并线路"
                    } else {
                        "单线模式 · 在线 $selectedCount / 共 ${iptvSourceList.size} 个 · 确定键切换选中，长按编辑"
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                val listState = rememberLazyListState()

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    contentPadding = PaddingValues(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (iptvSourceList.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    "暂无直播源",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    "点下方「粘贴添加」或「手动添加」，也可用左侧二维码在手机端添加",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                    itemsIndexed(iptvSourceList) { index, source ->
                        IptvSourceRow(
                            source = source,
                            isFirst = index == 0,
                            requestInitialFocus = index == 0,
                            onToggle = { onToggle(index, source) },
                            onEdit = { onEdit(index, source) },
                            onCopied = { onCopy(source) },
                            onDelete = { onDelete(index, source) },
                            onMoveUp = { onMoveUp(index) },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 底部标签栏（参考酷9：网络订阅 | 粘贴添加 | 手动添加）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IptvSourceBottomButton(
                modifier = Modifier.weight(1f),
                text = "网络订阅",
                highlighted = true,
                onClick = {},
            )
            IptvSourceBottomButton(
                modifier = Modifier.weight(1f),
                text = "粘贴添加",
                onClick = onPasteAdd,
            )
            IptvSourceBottomButton(
                modifier = Modifier.weight(1f),
                text = "手动添加",
                onClick = onManualAdd,
            )
        }
    }
}

/**
 * 左侧扫码面板
 */
@Composable
private fun IptvSourceScanPanel(
    modifier: Modifier = Modifier,
    serverUrl: String,
    requestInitialFocus: Boolean = false,
    onSelect: () -> Unit = {},
) {
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(requestInitialFocus) {
        if (requestInitialFocus) {
            focusRequester.saveRequestFocus()
        }
    }

    Column(modifier = modifier) {
        Text(
            "扫码输入 · 点击复制地址",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            serverUrl,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
        )

        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .width(230.dp)
                .height(230.dp)
                .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
                .focusRequester(focusRequester)
                .focusable()
                .handleKeyEvents(
                    isFocused = { isFocused },
                    focusRequester = focusRequester,
                    onSelect = onSelect,
                    onClick = onSelect,
                )
                .border(
                    width = 2.dp,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = MaterialTheme.shapes.medium,
                ),
        ) {
            Qrcode(
                modifier = Modifier
                    .size(230.dp),
                textProvider = { serverUrl },
            )
        }
    }
}

/**
 * 单线 / 多线 切换小按钮
 */
@Composable
private fun IptvSourceModeChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .height(32.dp)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .focusRequester(focusRequester)
            .focusable()
            .handleKeyEvents(
                isFocused = { isFocused },
                focusRequester = focusRequester,
                onSelect = onClick,
                onClick = onClick,
            )
            .background(
                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
            )
            .border(
                width = 2.dp,
                color = if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = MaterialTheme.shapes.small,
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * 直播源行（酷9 列表订阅样式）：「✓ 名称」圆角按钮 + 右侧 复制 / 删除 / 上移
 */
@Composable
private fun IptvSourceRow(
    source: IptvSource,
    isFirst: Boolean,
    requestInitialFocus: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onCopied: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(requestInitialFocus) {
        if (requestInitialFocus) {
            focusRequester.saveRequestFocus()
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
                .focusRequester(focusRequester)
                .focusable()
                .handleKeyEvents(
                    isFocused = { isFocused },
                    focusRequester = focusRequester,
                    onSelect = onToggle,
                    onLongSelect = onEdit,
                    onClick = onToggle,
                )
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                )
                .border(
                    width = 2.dp,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = MaterialTheme.shapes.medium,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val displayName = source.name.ifBlank { "未命名" }
            Text(
                text = if (source.enabled) "✓ $displayName" else displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (source.enabled) FontWeight.SemiBold else FontWeight.Normal,
                color = if (source.enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }

        IptvSourceActionButton(
            icon = Icons.Default.ContentCopy,
            contentDescription = "复制地址",
            onClick = onCopied,
        )
        IptvSourceActionButton(
            icon = Icons.Default.Delete,
            contentDescription = "删除",
            onClick = onDelete,
        )
        IptvSourceActionButton(
            icon = Icons.Default.Upload,
            contentDescription = "上移",
            enabled = !isFirst,
            onClick = onMoveUp,
        )
    }
}

/**
 * 行尾小图标按钮（复制 / 删除 / 上移）
 */
@Composable
private fun IptvSourceActionButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(48.dp)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .focusRequester(focusRequester)
            .focusable()
            .handleKeyEvents(
                isFocused = { isFocused },
                focusRequester = focusRequester,
                onSelect = { if (enabled) onClick() },
                onClick = { if (enabled) onClick() },
            )
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
            )
            .border(
                width = 2.dp,
                color = if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = MaterialTheme.shapes.medium,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.3f),
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * 底部标签按钮
 */
@Composable
private fun IptvSourceBottomButton(
    modifier: Modifier = Modifier,
    text: String,
    highlighted: Boolean = false,
    onClick: () -> Unit = {},
) {
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .height(46.dp)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .focusRequester(focusRequester)
            .focusable()
            .handleKeyEvents(
                isFocused = { isFocused },
                focusRequester = focusRequester,
                onSelect = onClick,
                onClick = onClick,
            )
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
            )
            .border(
                width = 2.dp,
                color = if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = MaterialTheme.shapes.medium,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * 添加 / 编辑直播源表单：自定义名称栏 + 地址栏
 */
@Composable
private fun IptvSourceFormPanel(
    modifier: Modifier = Modifier,
    form: IptvSourceForm,
    onFormChange: (IptvSourceForm) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = if (form.editIndex == null) "新增网络订阅" else "编辑网络订阅",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(14.dp))

        Text(
            "订阅名称",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        IptvSourceTextField(
            value = form.name,
            onValueChange = { onFormChange(form.copy(name = it)) },
            placeholder = "自定义名称，例如：央视直播源",
            requestInitialFocus = true,
        )

        Spacer(Modifier.height(14.dp))

        Text(
            "订阅地址",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        IptvSourceTextField(
            value = form.address,
            onValueChange = { onFormChange(form.copy(address = it)) },
            placeholder = "http(s):// 直播源链接，或 m3u / txt 直播源内容",
            singleLine = false,
            maxLines = 4,
        )

        form.notice?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IptvSourceBottomButton(
                modifier = Modifier.weight(1f),
                text = "取消",
                onClick = onCancel,
            )
            IptvSourceBottomButton(
                modifier = Modifier.weight(1f),
                text = "确定",
                highlighted = true,
                onClick = onSave,
            )
        }
    }
}

/**
 * 表单输入框（遥控器聚焦后按确定键调出输入法；也可接外接键盘直接输入）
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun IptvSourceTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    requestInitialFocus: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(requestInitialFocus) {
        if (requestInitialFocus) {
            focusRequester.saveRequestFocus()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium)
            .border(
                width = 2.dp,
                color = if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = MaterialTheme.shapes.medium,
            )
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
                ) {
                    keyboardController?.show()
                }
                false
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { isFocused = it.isFocused },
            textStyle = MaterialTheme.typography.titleMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            singleLine = singleLine,
            maxLines = maxLines,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { keyboardController?.hide() }),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

/**
 * 表单状态
 */
private data class IptvSourceForm(
    val editIndex: Int? = null,
    val name: String = "",
    val address: String = "",
    val notice: String? = null,
)

private sealed interface FormSaveResult {
    data class Success(val newList: IptvSourceList, val message: String) : FormSaveResult
    data class Error(val message: String) : FormSaveResult
}

/**
 * 单线模式：列表中只保留一个选中的直播源（优先 preferredActiveUrl，其次第一个已选中的，再次第一个非空源）
 */
private fun singleModeList(list: IptvSourceList, preferredActiveUrl: String?): IptvSourceList {
    val active = preferredActiveUrl?.let { url -> list.firstOrNull { it.url == url } }
        ?: list.firstOrNull { it.enabled && it.url.isNotBlank() }
        ?: list.firstOrNull { it.url.isNotBlank() }
        ?: return list
    return IptvSourceList(list.map {
        it.copy(enabled = it.url == active.url && it.isLocal == active.isLocal)
    })
}

/**
 * 默认名称：直播源 1、直播源 2 …（避免重名）
 */
private fun defaultSourceName(list: IptvSourceList): String {
    val names = list.map { it.name }.toSet()
    var i = list.size + 1
    while (names.contains("直播源 $i")) i++
    return "直播源 $i"
}

/**
 * 从剪贴板内容构建表单：链接填入地址栏；m3u / txt 文本保存为本地文件后填入地址栏
 */
private fun buildFormFromClipboard(clipboardText: String, list: IptvSourceList): IptvSourceForm {
    val text = clipboardText.trim()
    val defaultName = defaultSourceName(list)

    if (text.isBlank()) {
        return IptvSourceForm(
            name = defaultName,
            address = "",
            notice = "剪贴板为空，请手动填写名称和地址",
        )
    }

    val isHttpUrl = (text.startsWith("http://", true) || text.startsWith("https://", true)) &&
            !text.contains('\n') && !text.contains(' ')
    if (isHttpUrl) {
        return IptvSourceForm(
            name = defaultName,
            address = text,
            notice = "已从剪贴板填入直播源地址，可修改名称后保存",
        )
    }

    if (looksLikeIptvContent(text)) {
        val saved = resolveSourceAddress(text)
        if (saved != null) {
            val lines = text.lineSequence().count { it.isNotBlank() }
            return IptvSourceForm(
                name = defaultName,
                address = saved.first,
                notice = "已识别剪贴板中的直播源内容（$lines 行），将作为本地直播源保存",
            )
        }
    }

    return IptvSourceForm(
        name = defaultName,
        address = text,
        notice = "剪贴板内容不是以 http:// 或 https:// 开头的链接，请确认或修改地址",
    )
}

/**
 * 保存表单：新增或更新一条直播源
 */
private fun saveSourceForm(form: IptvSourceForm, list: IptvSourceList): FormSaveResult {
    val name = form.name.trim().ifBlank { defaultSourceName(list) }
    val rawAddress = form.address.trim()

    if (rawAddress.isBlank()) {
        return FormSaveResult.Error("请填写直播源地址")
    }

    val resolved = resolveSourceAddress(rawAddress)
        ?: return FormSaveResult.Error("地址需以 http:// 或 https:// 开头，或为本地直播源文件路径 / m3u 内容")

    val duplicateIndex = list.withIndex()
        .firstOrNull { (idx, source) -> idx != form.editIndex && source.url == resolved.first }
        ?.index ?: -1
    if (duplicateIndex >= 0) {
        return FormSaveResult.Error("该直播源地址已存在：${list[duplicateIndex].name.ifBlank { "未命名" }}")
    }

    val editingIndex = form.editIndex?.takeIf { list.getOrNull(it) != null }

    if (editingIndex == null) {
        val source = IptvSource(
            name = name,
            url = resolved.first,
            isLocal = resolved.second,
            enabled = true,
        )
        val newList = IptvSourceList(list + source)
        return FormSaveResult.Success(
            newList = newList,
            message = "已添加直播源：$name",
        )
    }

    val old = list[editingIndex]
    val updated = old.copy(name = name, url = resolved.first, isLocal = resolved.second)
    val newList = IptvSourceList(list.toMutableList().also { it[editingIndex] = updated })
    return FormSaveResult.Success(
        newList = newList,
        message = "已保存直播源：$name",
    )
}

/**
 * 解析地址栏内容：返回 (最终地址, 是否本地)
 * - http(s) 链接 → 远程直播源
 * - 本地文件路径 → 本地直播源
 * - m3u / txt 直播源内容 → 写入缓存目录后作为本地直播源
 */
private fun resolveSourceAddress(address: String): Pair<String, Boolean>? {
    val text = address.trim()
    if (text.isEmpty()) return null

    val isHttpUrl = (text.startsWith("http://", true) || text.startsWith("https://", true)) &&
            !text.contains('\n') && !text.contains(' ')
    if (isHttpUrl) return text to false

    val isFilePath = !text.contains('\n') &&
            (text.startsWith("/") || Regex("^[A-Za-z]:[\\\\/]").containsMatchIn(text))
    if (isFilePath) return text to true

    if (looksLikeIptvContent(text)) {
        return try {
            val file = File(Globals.cacheDir, "iptv-${System.currentTimeMillis()}.txt")
            file.writeText(text)
            file.path to true
        } catch (e: Exception) {
            null
        }
    }

    return null
}

private fun looksLikeIptvContent(text: String): Boolean =
    text.contains("#EXTM3U", true) || text.lineSequence().any { line ->
        val l = line.trim()
        l.startsWith("http://", true) || l.startsWith("https://", true) ||
                (l.contains(",") && (l.contains("http://") || l.contains("https://")))
    }

@Preview(device = "id:Android TV (720p)")
@Composable
private fun IptvSourceScreenPreview() {
    MyTVTheme {
        PreviewWithLayoutGrids {
            IptvSourceScreen(
                iptvSourceListProvider = {
                    IptvSourceList(
                        listOf(
                            IptvSource(name = "虎牙一起看", url = "http://1.2.3.4/iptv.m3u"),
                            IptvSource(name = "斗鱼一起看", url = "http://1.2.3.5/iptv.m3u"),
                            IptvSource(name = "央视频直播", url = "http://1.2.3.6/iptv.m3u"),
                        )
                    )
                },
            )
        }
    }
}
