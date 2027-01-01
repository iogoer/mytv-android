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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * 自定义直播源管理界面：
 * 左侧「扫码输入」二维码，右侧直播源列表，每行带 复制 / 删除 / 上移 按钮，底部为「粘贴地址添加」
 */
@Composable
fun IptvSourceScreen(
    modifier: Modifier = Modifier,
    iptvSourceListProvider: () -> IptvSourceList = { IptvSourceList() },
    currentIptvSourceProvider: () -> IptvSource = { IptvSource() },
    onIptvSourceSelected: (IptvSource) -> Unit = {},
    onIptvSourceAdded: (IptvSource) -> Unit = {},
    onIptvSourceDeleted: (IptvSource) -> Unit = {},
    onIptvSourceListChanged: (IptvSourceList) -> Unit = {},
    onClose: () -> Unit = {},
) {
    val iptvSourceList = iptvSourceListProvider()
    val currentIptvSource = currentIptvSourceProvider()
    val currentIptvSourceIdx = iptvSourceList.indexOf(currentIptvSource)

    val clipboardManager = LocalClipboardManager.current
    val serverUrl = HttpServer.serverUrl

    Drawer(
        position = DrawerPosition.Bottom,
        onDismissRequest = onClose,
    ) {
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
                    onSelect = {
                        clipboardManager.setText(AnnotatedString(serverUrl))
                        Snackbar.show("已复制添加页地址：$serverUrl")
                    },
                )

                // 右侧：标题 + 直播源列表（每行：名称 + 复制 / 删除 / 上移）
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Text(
                        text = "自定义直播源",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(8.dp))

                    val listState = rememberLazyListState(max(0, currentIptvSourceIdx - 2))

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        state = listState,
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (iptvSourceList.isEmpty()) {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        "暂无直播源",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        "用左侧二维码扫码添加，或点下方「粘贴地址添加」",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        itemsIndexed(iptvSourceList) { index, source ->
                            IptvSourceRow(
                                source = source,
                                isSelected = index == currentIptvSourceIdx,
                                requestInitialFocus = index == max(0, currentIptvSourceIdx),
                                canMoveUp = index > 0,
                                onSelected = { onIptvSourceSelected(source) },
                                onCopied = {
                                    clipboardManager.setText(AnnotatedString(source.url))
                                    Snackbar.show("已复制直播源地址：${source.name}")
                                },
                                onDelete = { onIptvSourceDeleted(source) },
                                onMoveUp = {
                                    if (index > 0) {
                                        val moved = iptvSourceList.toMutableList()
                                        val item = moved.removeAt(index)
                                        moved.add(index - 1, item)
                                        onIptvSourceListChanged(IptvSourceList(moved))
                                    }
                                },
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
                    requestInitialFocus = false,
                    onSelect = {
                        handleClipboardAdd(
                            clipboardText = clipboardManager.getText()?.text?.trim().orEmpty(),
                            onIptvSourceAdded = onIptvSourceAdded,
                        )
                    },
                )
            }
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
 * 直播源行：名称按钮 + 复制 / 删除 / 上移
 */
@Composable
private fun IptvSourceRow(
    source: IptvSource,
    isSelected: Boolean,
    requestInitialFocus: Boolean,
    canMoveUp: Boolean,
    onSelected: () -> Unit,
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
                .height(46.dp)
                .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
                .focusRequester(focusRequester)
                .focusable()
                .handleKeyEvents(
                    isFocused = { isFocused },
                    focusRequester = focusRequester,
                    onSelect = onSelected,
                )
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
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
                text = (if (isSelected) "✓ " else "") + source.name.ifBlank { source.url },
                modifier = Modifier.padding(horizontal = 14.dp),
                style = MaterialTheme.typography.titleMedium,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IptvSourceActionButton(
            icon = Icons.Default.ContentCopy,
            contentDescription = "复制",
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
            enabled = canMoveUp,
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
 * 底部宽按钮（类似截图底部的分类按钮）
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
 * 处理剪贴板内容：链接作为远程直播源，m3u/txt 文本写入缓存文件作为本地直播源
 */
private fun handleClipboardAdd(
    clipboardText: String,
    onIptvSourceAdded: (IptvSource) -> Unit,
) {
    if (clipboardText.isBlank()) {
        Snackbar.show("剪贴板为空，请先复制直播源链接或内容", type = SnackbarType.ERROR)
        return
    }

    val name = "剪贴板添加 ${SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date())}"

    val isUrl = (clipboardText.startsWith("http://", true) || clipboardText.startsWith("https://", true))
            && !clipboardText.contains('\n') && !clipboardText.contains(' ')

    if (isUrl) {
        onIptvSourceAdded(IptvSource(name = name, url = clipboardText))
        Snackbar.show("已添加直播源：$name")
        return
    }

    val looksLikeIptvContent = clipboardText.contains("#EXTM3U", true)
            || clipboardText.lineSequence().any { line ->
        val l = line.trim()
        l.startsWith("http://", true) || l.startsWith("https://", true) ||
                (l.contains(",") && (l.contains("http://") || l.contains("https://")))
    }

    if (!looksLikeIptvContent) {
        Snackbar.show(
            "无法识别剪贴板内容，请复制 http(s) 直播源链接或 m3u / txt 直播源内容",
            type = SnackbarType.ERROR,
        )
        return
    }

    try {
        val file = File(Globals.cacheDir, "iptv-${System.currentTimeMillis()}.txt")
        file.writeText(clipboardText)
        onIptvSourceAdded(IptvSource(name = name, url = file.path, isLocal = true))
        Snackbar.show("已添加直播源：$name")
    } catch (e: Exception) {
        Snackbar.show("保存剪贴板直播源失败：${e.message}", type = SnackbarType.ERROR)
    }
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
                            IptvSource(name = "直播源2", url = "http://1.2.3.4/iptv.m3u"),
                        )
                    )
                },
                currentIptvSourceProvider = {
                    IptvSource(name = "直播源1", url = "http://1.2.3.4/iptv.m3u")
                },
            )
        }
    }
}
