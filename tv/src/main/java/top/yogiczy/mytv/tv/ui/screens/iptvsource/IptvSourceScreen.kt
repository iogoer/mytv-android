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
import androidx.compose.material.icons.filled.Edit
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
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.saveRequestFocus
import top.yogiczy.mytv.tv.utlis.HttpServer
import java.io.File

/**
 * 自定义直播源管理界面（参考「订阅管理 · 列表订阅」排版）：
 * 左侧「扫码输入」二维码；右侧直播源列表，每行 = 启用开关 + 名称/地址两行 + 编辑/复制/删除/上移；
 * 底部为「粘贴地址添加」（弹出自定义名称栏 + 地址栏表单）与「手动添加」。
 * 支持同时开启多个直播源在线，频道按分组/频道名自动合并。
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

    Drawer(
        position = DrawerPosition.Bottom,
        onDismissRequest = onClose,
    ) {
        val currentForm = form
        if (currentForm == null) {
            IptvSourceMainPanel(
                modifier = modifier.fillMaxWidth(),
                iptvSourceList = iptvSourceList,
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
                onToggleEnabled = { index, source ->
                    val updated = iptvSourceList.toMutableList()
                    val toggled = source.copy(enabled = !source.enabled)
                    updated[index] = toggled
                    onIptvSourceListChanged(IptvSourceList(updated))
                    Snackbar.show(
                        if (toggled.enabled) "已开启直播源：${source.name.ifBlank { "未命名" }}"
                        else "已关闭直播源：${source.name.ifBlank { "未命名" }}"
                    )
                },
                onCopy = { source ->
                    clipboardManager.setText(AnnotatedString(source.url))
                    Snackbar.show("已复制直播源地址：${source.name.ifBlank { "未命名" }}")
                },
                onDelete = { index, source ->
                    val updated = iptvSourceList.toMutableList()
                    updated.removeAt(index)
                    onIptvSourceListChanged(IptvSourceList(updated))
                    Snackbar.show("已删除直播源：${source.name.ifBlank { "未命名" }}")
                },
                onMoveUp = { index ->
                    if (index > 0) {
                        val moved = iptvSourceList.toMutableList()
                        val item = moved.removeAt(index)
                        moved.add(index - 1, item)
                        onIptvSourceListChanged(IptvSourceList(moved))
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
                            onIptvSourceListChanged(result.newList)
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
    serverUrl: String,
    onCopyServerUrl: () -> Unit,
    onPasteAdd: () -> Unit,
    onManualAdd: () -> Unit,
    onEdit: (Int, IptvSource) -> Unit,
    onToggleEnabled: (Int, IptvSource) -> Unit,
    onCopy: (IptvSource) -> Unit,
    onDelete: (Int, IptvSource) -> Unit,
    onMoveUp: (Int) -> Unit,
) {
    val onlineCount = iptvSourceList.count { it.enabled && it.url.isNotBlank() }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(330.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // 左侧：扫码输入（二维码 + 添加页地址）
            IptvSourceScanPanel(
                modifier = Modifier.width(230.dp).fillMaxHeight(),
                serverUrl = serverUrl,
                requestInitialFocus = iptvSourceList.isEmpty(),
                onSelect = onCopyServerUrl,
            )

            // 右侧：标题 + 在线概况 + 直播源列表
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Text(
                    text = "自定义直播源",
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (iptvSourceList.isEmpty()) "支持同时开启多个直播源在线，频道自动合并"
                    else "在线 $onlineCount / 共 ${iptvSourceList.size} 个 · 可同时开启多个，频道自动合并",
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
                    verticalArrangement = Arrangement.spacedBy(10.dp),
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
                                    "点下方「粘贴地址添加」或「手动添加」，也可用左侧二维码在手机端添加",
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
                            onToggleEnabled = { onToggleEnabled(index, source) },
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

        // 底部操作栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IptvSourceBottomButton(
                modifier = Modifier.weight(1f),
                text = "粘贴地址添加",
                highlighted = true,
                onSelect = onPasteAdd,
            )
            IptvSourceBottomButton(
                modifier = Modifier.weight(1f),
                text = "手动添加",
                onSelect = onManualAdd,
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
                )
                .border(
                    width = 2.dp,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = MaterialTheme.shapes.medium,
                ),
        ) {
            Qrcode(
                modifier = Modifier
                    .size(230.dp)
                    .padding(2.dp),
                textProvider = { serverUrl },
            )
        }
    }
}

/**
 * 直播源行（列表订阅样式）：启用开关 + 名称/地址两行 + 编辑 / 复制 / 删除 / 上移
 */
@Composable
private fun IptvSourceRow(
    source: IptvSource,
    isFirst: Boolean,
    requestInitialFocus: Boolean,
    onToggleEnabled: () -> Unit,
    onEdit: () -> Unit,
    onCopied: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IptvSourceToggleButton(
            enabled = source.enabled,
            requestInitialFocus = requestInitialFocus,
            onClick = onToggleEnabled,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = source.name.ifBlank { "未命名" },
                style = MaterialTheme.typography.titleMedium,
                color = if (source.enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = source.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IptvSourceActionButton(
            icon = Icons.Default.Edit,
            contentDescription = "编辑",
            onClick = onEdit,
        )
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
 * 启用开关（开/关）
 */
@Composable
private fun IptvSourceToggleButton(
    enabled: Boolean,
    requestInitialFocus: Boolean = false,
    onClick: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(requestInitialFocus) {
        if (requestInitialFocus) {
            focusRequester.saveRequestFocus()
        }
    }

    Box(
        modifier = Modifier
            .size(46.dp)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .focusRequester(focusRequester)
            .focusable()
            .handleKeyEvents(
                isFocused = { isFocused },
                focusRequester = focusRequester,
                onSelect = onClick,
            )
            .background(
                color = if (enabled) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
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
            text = if (enabled) "开" else "关",
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 行尾小图标按钮（编辑 / 复制 / 删除 / 上移）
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
            .size(46.dp)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .focusRequester(focusRequester)
            .focusable()
            .handleKeyEvents(
                isFocused = { isFocused },
                focusRequester = focusRequester,
                onSelect = { if (enabled) onClick() },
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
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * 底部宽按钮
 */
@Composable
private fun IptvSourceBottomButton(
    modifier: Modifier = Modifier,
    text: String,
    highlighted: Boolean = false,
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

    Box(
        modifier = modifier
            .height(46.dp)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .focusRequester(focusRequester)
            .focusable()
            .handleKeyEvents(
                isFocused = { isFocused },
                focusRequester = focusRequester,
                onSelect = onSelect,
            )
            .background(
                color = if (highlighted) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.large,
            )
            .border(
                width = 2.dp,
                color = if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = MaterialTheme.shapes.large,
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
            text = if (form.editIndex == null) "添加直播源" else "编辑直播源",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(14.dp))

        Text(
            "名称",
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
            "地址",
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
                onSelect = onCancel,
            )
            IptvSourceBottomButton(
                modifier = Modifier.weight(1f),
                text = "保存",
                highlighted = true,
                onSelect = onSave,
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
        val onlineCount = newList.count { it.enabled && it.url.isNotBlank() }
        return FormSaveResult.Success(
            newList = newList,
            message = "已添加直播源：$name（当前在线 $onlineCount 个）",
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
                            IptvSource(name = "直播源1", url = "http://1.2.3.4/iptv.m3u"),
                            IptvSource(name = "直播源2", url = "http://1.2.3.4/iptv.m3u", enabled = false),
                        )
                    )
                },
            )
        }
    }
}
