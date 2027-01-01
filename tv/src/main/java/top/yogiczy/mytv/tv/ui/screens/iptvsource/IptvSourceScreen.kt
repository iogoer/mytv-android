package top.yogiczy.mytv.tv.ui.screens.iptvsource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.Text
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSourceList
import top.yogiczy.mytv.core.data.utils.Globals
import top.yogiczy.mytv.tv.ui.material.Drawer
import top.yogiczy.mytv.tv.ui.material.DrawerPosition
import top.yogiczy.mytv.tv.ui.material.LocalPopupManager
import top.yogiczy.mytv.tv.ui.material.SimplePopup
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.screens.iptvsource.components.IptvSourceItem
import top.yogiczy.mytv.tv.ui.screens.settings.components.SettingsCategoryPush
import top.yogiczy.mytv.tv.ui.theme.MyTVTheme
import top.yogiczy.mytv.tv.ui.tooling.PreviewWithLayoutGrids
import top.yogiczy.mytv.tv.ui.utils.focusOnLaunchedSaveable
import top.yogiczy.mytv.tv.ui.utils.handleKeyEvents
import top.yogiczy.mytv.tv.ui.utils.ifElse
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun IptvSourceScreen(
    modifier: Modifier = Modifier,
    iptvSourceListProvider: () -> IptvSourceList = { IptvSourceList() },
    currentIptvSourceProvider: () -> IptvSource = { IptvSource() },
    onIptvSourceSelected: (IptvSource) -> Unit = {},
    onIptvSourceAdded: (IptvSource) -> Unit = {},
    onIptvSourceDeleted: (IptvSource) -> Unit = {},
    onClose: () -> Unit = {},
) {
    val iptvSourceList = iptvSourceListProvider()
    val currentIptvSource = currentIptvSourceProvider()
    val currentIptvSourceIdx = iptvSourceList.indexOf(currentIptvSource)

    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current

    Drawer(
        position = DrawerPosition.Bottom,
        onDismissRequest = onClose,
        header = { Text("自定义直播源") },
    ) {
        val listState = rememberLazyListState(max(0, currentIptvSourceIdx - 2))

        LazyColumn(
            modifier = modifier.height(320.dp),
            state = listState,
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(iptvSourceList) { index, source ->
                IptvSourceItem(
                    modifier = Modifier.ifElse(
                        max(0, currentIptvSourceIdx) == index,
                        Modifier.focusOnLaunchedSaveable(iptvSourceList),
                    ),
                    iptvSourceProvider = { source },
                    isSelectedProvider = { index == currentIptvSourceIdx },
                    onSelected = { onIptvSourceSelected(source) },
                    onDeleted = {
                        if (iptvSourceList.isNotEmpty() && source == iptvSourceList.last()) {
                            focusManager.moveFocus(FocusDirection.Up)
                        }
                        onIptvSourceDeleted(source)
                    },
                )
            }

            item {
                val popupManager = LocalPopupManager.current
                val focusRequester = remember { FocusRequester() }
                var isFocused by remember { mutableStateOf(false) }
                var showPush by remember { mutableStateOf(false) }

                ListItem(
                    modifier = modifier
                        .focusRequester(focusRequester)
                        .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
                        .handleKeyEvents(
                            isFocused = { isFocused },
                            focusRequester = focusRequester,
                            onSelect = {
                                popupManager.push(focusRequester, true)
                                showPush = true
                            },
                        ),
                    selected = false,
                    onClick = {},
                    headlineContent = {
                        Text("扫码添加直播源")
                    },
                    supportingContent = {
                        Text("手机扫码打开添加页面（支持链接 / 文件 / 文本），推送后自动出现在本列表")
                    },
                )

                SimplePopup(
                    visibleProvider = { showPush },
                    onDismissRequest = { showPush = false },
                ) {
                    SettingsCategoryPush()
                }
            }

            item {
                val focusRequester = remember { FocusRequester() }
                var isFocused by remember { mutableStateOf(false) }

                ListItem(
                    modifier = modifier
                        .focusRequester(focusRequester)
                        .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
                        .handleKeyEvents(
                            isFocused = { isFocused },
                            focusRequester = focusRequester,
                            onSelect = {
                                handleClipboardAdd(
                                    clipboardText = clipboardManager.getText()?.text?.trim().orEmpty(),
                                    onIptvSourceAdded = onIptvSourceAdded,
                                )
                            },
                        ),
                    selected = false,
                    onClick = {},
                    headlineContent = {
                        Text("直接粘贴添加")
                    },
                    supportingContent = {
                        Text("读取剪贴板：http(s) 直播源链接，或 m3u / txt 直播源内容")
                    },
                )
            }
        }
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
