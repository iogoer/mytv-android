package top.yogiczy.mytv.tv.ui.screens.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retry
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yogiczy.mytv.core.data.entities.channel.Channel
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroup
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList
import top.yogiczy.mytv.core.data.entities.channel.ChannelGroupList.Companion.channelList
import top.yogiczy.mytv.core.data.entities.channel.ChannelList
import top.yogiczy.mytv.core.data.entities.epg.EpgList
import top.yogiczy.mytv.core.data.entities.iptvsource.IptvSource
import top.yogiczy.mytv.core.data.repositories.epg.EpgRepository
import top.yogiczy.mytv.core.data.repositories.iptv.IptvRepository
import top.yogiczy.mytv.core.data.utils.ChannelUtil
import top.yogiczy.mytv.core.data.utils.Constants
import top.yogiczy.mytv.tv.ui.material.Snackbar
import top.yogiczy.mytv.tv.ui.material.SnackbarType
import top.yogiczy.mytv.tv.ui.utils.Configs

class MainViewModel : ViewModel() {
    private val _uiState = MutableStateFlow<MainUiState>(MainUiState.Loading())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        init()
    }

    /**
     * 当前在线的直播源：列表中所有已启用且地址非空的直播源
     */
    private fun onlineSources(): List<IptvSource> =
        Configs.iptvSourceList.filter { it.enabled && it.url.isNotBlank() }

    fun init() {
        viewModelScope.launch {
            val sources = onlineSources()
            if (sources.isEmpty()) {
                _uiState.value = MainUiState.Error("尚未启用直播源，请前往「系统设置-直播源-自定义直播源」添加并开启")
                return@launch
            }
            _uiState.value = MainUiState.Loading()
            refreshChannel(sources)
            refreshEpg()
        }
    }

    /**
     * 同时拉取所有已启用的直播源，按「分组名 / 频道名」合并，同一频道的多条线路会自动叠加（去重）
     */
    private suspend fun refreshChannel(sources: List<IptvSource>) {
        try {
            val results = coroutineScope {
                sources.map { source ->
                    async {
                        var lastError: String? = null
                        for (attempt in 0..Constants.HTTP_RETRY_COUNT) {
                            try {
                                val groupList = withContext(Dispatchers.IO) {
                                    IptvRepository(source).getChannelGroupList(
                                        cacheTime = Configs.iptvSourceCacheTime
                                    )
                                }
                                return@async SourceFetchResult(source = source, groupList = groupList)
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: Exception) {
                                lastError = ex.message ?: "获取直播源失败，请检查网络连接"
                                if (attempt < Constants.HTTP_RETRY_COUNT) {
                                    _uiState.value = MainUiState.Loading(
                                        "获取直播源「${source.name.ifBlank { "未命名" }}」(${attempt + 1}/${Constants.HTTP_RETRY_COUNT})..."
                                    )
                                    delay(Constants.HTTP_RETRY_INTERVAL)
                                }
                            }
                        }
                        SourceFetchResult(source = source, error = lastError)
                    }
                }.awaitAll()
            }

            val succeeded = results.filter { it.groupList != null }
            val failed = results.filter { it.groupList == null }

            if (succeeded.isEmpty()) {
                throw Exception(failed.firstOrNull()?.error ?: "获取直播源失败，请检查网络连接")
            }

            val merged = mergeChannelGroupList(succeeded.map { it.groupList!! })
            _uiState.value = MainUiState.Ready(channelGroupList = hybridChannel(merged))

            if (failed.isNotEmpty()) {
                Snackbar.show(
                    "以下直播源获取失败：${failed.joinToString("、") { it.source.name.ifBlank { "未命名" } }}",
                    type = SnackbarType.ERROR,
                )
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            _uiState.value = MainUiState.Error(ex.message)
        }
    }

    /**
     * 合并多个直播源的分组 / 频道：
     * 分组按首次出现顺序合并；同名频道合并为一条，线路列表叠加去重
     */
    private fun mergeChannelGroupList(groupLists: List<ChannelGroupList>): ChannelGroupList {
        val groupMap = LinkedHashMap<String, MutableList<Channel>>()
        groupLists.forEach { groupList ->
            groupList.forEach { group ->
                val channels = groupMap.getOrPut(group.name) { mutableListOf() }
                group.channelList.forEach { channel ->
                    val idx = channels.indexOfFirst { it.name == channel.name }
                    if (idx >= 0) {
                        val old = channels[idx]
                        channels[idx] = old.copy(
                            urlList = (old.urlList + channel.urlList).distinct(),
                        )
                    } else {
                        channels.add(channel)
                    }
                }
            }
        }

        return ChannelGroupList(
            groupMap.map { (name, channels) ->
                ChannelGroup(name = name, channelList = ChannelList(channels.toList()))
            }
        )
    }

    private suspend fun hybridChannel(channelGroupList: ChannelGroupList) =
        withContext(Dispatchers.Default) {
            val hybridMode = Configs.iptvHybridMode
            return@withContext when (hybridMode) {
                Configs.IptvHybridMode.DISABLE -> channelGroupList
                Configs.IptvHybridMode.IPTV_FIRST -> {
                    ChannelGroupList(channelGroupList.map { group ->
                        group.copy(channelList = ChannelList(group.channelList.map { channel ->
                            channel.copy(
                                urlList = channel.urlList.plus(
                                    ChannelUtil.getHybridWebViewUrl(channel.name) ?: emptyList()
                                )
                            )
                        }))
                    })
                }

                Configs.IptvHybridMode.HYBRID_FIRST -> {
                    ChannelGroupList(channelGroupList.map { group ->
                        group.copy(channelList = ChannelList(group.channelList.map { channel ->
                            channel.copy(
                                urlList = (ChannelUtil.getHybridWebViewUrl(channel.name)
                                    ?: emptyList())
                                    .plus(channel.urlList)
                            )
                        }))
                    })
                }
            }
        }

    private suspend fun refreshEpg() {
        if (!Configs.epgEnable) return

        if (_uiState.value is MainUiState.Ready) {
            EpgList.clearCache()
            val channelGroupList = (_uiState.value as MainUiState.Ready).channelGroupList

            flow {
                emit(
                    EpgRepository(Configs.epgSourceCurrent).getEpgList(
                        filteredChannels = channelGroupList.channelList.map { it.epgName },
                        refreshTimeThreshold = Configs.epgRefreshTimeThreshold,
                    )
                )
            }
                .retry(Constants.HTTP_RETRY_COUNT) { delay(Constants.HTTP_RETRY_INTERVAL); true }
                .catch {
                    emit(EpgList())
                    Snackbar.show("节目单获取失败，请检查网络连接", type = SnackbarType.ERROR)
                }
                .map { epgList ->
                    _uiState.value = (_uiState.value as MainUiState.Ready).copy(epgList = epgList)
                }
                .collect()
        }
    }

    private data class SourceFetchResult(
        val source: IptvSource,
        val groupList: ChannelGroupList? = null,
        val error: String? = null,
    )
}

sealed interface MainUiState {
    data class Loading(val message: String? = null) : MainUiState
    data class Error(val message: String? = null) : MainUiState
    data class Ready(
        val channelGroupList: ChannelGroupList = ChannelGroupList(),
        val epgList: EpgList = EpgList(),
    ) : MainUiState
}
