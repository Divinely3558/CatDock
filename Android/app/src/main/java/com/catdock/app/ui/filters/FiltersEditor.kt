package com.catdock.app.ui.filters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.data.ApiException
import com.catdock.app.data.AppRepository
import com.catdock.app.data.AuthExpiredException
import com.catdock.app.data.DedupRule
import com.catdock.app.data.FilterConfig
import com.catdock.app.ui.ScreenModel
import com.catdock.app.ui.components.CatDivider
import com.catdock.app.ui.components.CatFormCell
import com.catdock.app.ui.components.CatGroup
import com.catdock.app.ui.components.CatPrimaryButton
import com.catdock.app.ui.components.CatSkeleton
import com.catdock.app.ui.components.CatSwitch
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.components.catPressable
import com.catdock.app.ui.rememberScreenModel
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** 过滤规则模型：加载 + 保存（管理员走 /admin/filters，下载用户走 /filters） */
class FiltersModel(private val repo: AppRepository, private val isAdmin: Boolean) : ScreenModel() {

    val config = MutableStateFlow(FilterConfig())
    val loading = MutableStateFlow(true)
    val error = MutableStateFlow<String?>(null)
    // 鉴权失效：禁用保存，避免把服务端已有规则覆盖成默认空值
    val authExpired = MutableStateFlow(false)

    init {
        scope.launch {
            try {
                config.value = repo.filters(isAdmin)
            } catch (e: AuthExpiredException) {
                authExpired.value = true
                error.value = e.message ?: "登录已过期"
            } catch (e: Exception) {
                error.value = e.message ?: "加载失败"
            } finally {
                loading.value = false
            }
        }
    }

    fun save(onDone: (String) -> Unit, onExpired: (String) -> Unit) {
        error.value = null
        scope.launch {
            try {
                onDone(repo.saveFilters(config.value, isAdmin))
            } catch (e: AuthExpiredException) {
                onExpired(e.message ?: "登录已过期")
            } catch (e: ApiException) {
                error.value = e.message ?: "保存失败"
            } catch (e: Exception) {
                error.value = "网络错误：${e.message ?: ""}"
            }
        }
    }
}

/**
 * 与网页 `.filter-editor` 同构的三段编辑器：
 * 拦截广告关键字 / 文件名过滤 / 文件名去重（按顺序应用正则替换）。
 */
@Composable
fun FiltersEditor(
    isAdmin: Boolean,
    repository: AppRepository,
    onAuthExpired: (String) -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val vm = rememberScreenModel(isAdmin) { FiltersModel(repository, isAdmin) }
    val cfg by vm.config.collectAsState()
    val loading by vm.loading.collectAsState()
    val error by vm.error.collectAsState()
    val authExpired by vm.authExpired.collectAsState()
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(authExpired) {
        if (authExpired) onAuthExpired(error ?: "登录已过期")
    }
    LaunchedEffect(cfg) { notice = null }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spec.groupGap.dp)) {
        if (loading) {
            CatSkeleton(rows = 3)
            return@Column
        }

        KeywordGroup(
            title = "拦截广告关键字",
            hint = "链接或文件名含关键字即拦截",
            enabled = cfg.keywords.enabled,
            items = cfg.keywords.list,
            onToggle = { vm.config.value = cfg.copy(keywords = cfg.keywords.copy(enabled = it)) },
            onAdd = { added ->
                val merged = (cfg.keywords.list + added).distinct()
                vm.config.value = cfg.copy(keywords = cfg.keywords.copy(list = merged))
            },
            onRemove = { kw ->
                vm.config.value = cfg.copy(keywords = cfg.keywords.copy(list = cfg.keywords.list - kw))
            },
        )

        KeywordGroup(
            title = "文件名过滤",
            hint = "从文件名中删除这些关键字",
            enabled = cfg.filenameFilter.enabled,
            items = cfg.filenameFilter.list,
            onToggle = { vm.config.value = cfg.copy(filenameFilter = cfg.filenameFilter.copy(enabled = it)) },
            onAdd = { added ->
                val merged = (cfg.filenameFilter.list + added).distinct()
                vm.config.value = cfg.copy(filenameFilter = cfg.filenameFilter.copy(list = merged))
            },
            onRemove = { kw ->
                vm.config.value =
                    cfg.copy(filenameFilter = cfg.filenameFilter.copy(list = cfg.filenameFilter.list - kw))
            },
        )

        DedupSection(cfg = cfg, vm = vm)

        error?.let {
            Text(it, modifier = Modifier.padding(horizontal = spec.rowPadding.dp), fontSize = 13.sp, color = p.danger)
        }
        notice?.let {
            Text(it, modifier = Modifier.padding(horizontal = spec.rowPadding.dp), fontSize = 13.sp, color = p.text2)
        }

        // 主操作固定在内容末尾，不悬浮
        CatPrimaryButton(
            modifier = Modifier.padding(horizontal = spec.rowPadding.dp),
            text = "保存过滤规则",
            enabled = !authExpired,
            onClick = { vm.save(onDone = { notice = it }, onExpired = onAuthExpired) },
        )
    }
}

@Composable
private fun SwitchHeader(
    title: String,
    hint: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = spec.rowHeightDouble.dp)
            .padding(horizontal = spec.rowPadding.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = p.text, maxLines = 1)
            Text(hint, fontSize = 13.sp, color = p.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        CatSwitch(checked = enabled, onCheckedChange = onToggle)
    }
}

@Composable
private fun KeywordGroup(
    title: String,
    hint: String,
    enabled: Boolean,
    items: List<String>,
    onToggle: (Boolean) -> Unit,
    onAdd: (List<String>) -> Unit,
    onRemove: (String) -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    var input by remember { mutableStateOf("") }

    CatGroup(plain = true) {
        SwitchHeader(title, hint, enabled, onToggle)
        items.forEach { kw ->
            CatDivider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = spec.rowHeight.dp)
                    .padding(horizontal = spec.rowPadding.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    kw,
                    modifier = Modifier.weight(1f),
                    fontSize = 16.sp,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CatTextAction("删除", danger = true, onClick = { onRemove(kw) })
            }
        }
        CatDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = spec.rowHeight.dp)
                .padding(start = spec.rowPadding.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 16.sp, color = p.text),
                cursorBrush = SolidColor(p.primary),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (input.isEmpty()) {
                            Text("输入关键字，逗号分隔", fontSize = 14.sp, color = p.text3, maxLines = 1)
                        }
                        inner()
                    }
                },
            )
            CatTextAction(
                text = "添加",
                enabled = input.isNotBlank(),
                onClick = {
                    onAdd(input.split(',', '，').map { it.trim() }.filter { it.isNotEmpty() })
                    input = ""
                },
            )
        }
    }
}

@Composable
private fun DedupSection(cfg: FilterConfig, vm: FiltersModel) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    CatGroup(plain = true) {
        SwitchHeader(
            title = "文件名去重",
            hint = "按顺序应用正则替换",
            enabled = cfg.filenameDedup.enabled,
            onToggle = { vm.config.value = cfg.copy(filenameDedup = cfg.filenameDedup.copy(enabled = it)) },
        )
    }
    cfg.filenameDedup.rules.forEachIndexed { index, rule ->
        CatGroup(plain = true) {
            CatFormCell(
                label = "查找",
                value = rule.pattern,
                onValueChange = { v -> setRule(vm, cfg, index) { it.copy(pattern = v) } },
                placeholder = "正则表达式",
            )
            CatDivider()
            CatFormCell(
                label = "替换为",
                value = rule.replacement,
                onValueChange = { v -> setRule(vm, cfg, index) { it.copy(replacement = v) } },
                placeholder = "留空表示删除匹配",
            )
            CatDivider()
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = spec.rowHeight.dp)
                    .catPressable(onClick = {
                        vm.config.value = cfg.copy(
                            filenameDedup = cfg.filenameDedup.copy(
                                rules = cfg.filenameDedup.rules.toMutableList().also { it.removeAt(index) },
                            ),
                        )
                    }),
                contentAlignment = Alignment.Center,
            ) {
                Text("删除这条规则", fontSize = 16.sp, color = p.danger)
            }
        }
    }
    CatGroup(plain = true) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = spec.rowHeight.dp)
                .catPressable(onClick = {
                    vm.config.value = cfg.copy(
                        filenameDedup = cfg.filenameDedup.copy(rules = cfg.filenameDedup.rules + DedupRule()),
                    )
                }),
            contentAlignment = Alignment.Center,
        ) {
            Text("添加规则", fontSize = 17.sp, color = p.primary)
        }
    }
}

private fun setRule(
    vm: FiltersModel,
    cfg: FilterConfig,
    index: Int,
    edit: (DedupRule) -> DedupRule,
) {
    val rules = cfg.filenameDedup.rules.toMutableList()
    rules[index] = edit(rules[index])
    vm.config.value = cfg.copy(filenameDedup = cfg.filenameDedup.copy(rules = rules))
}
