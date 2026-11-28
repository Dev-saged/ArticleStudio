package com.sajed.articlestudio.ui.pipe

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sajed.articlestudio.engine.Performance
import com.sajed.articlestudio.engine.PlanHints
import com.sajed.articlestudio.engine.SiteStore
import com.sajed.articlestudio.ui.theme.AppTheme
import com.sajed.articlestudio.ui.theme.ltr
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PerfViewModel @Inject constructor(private val perf: Performance, private val sites: SiteStore) : ViewModel() {
    val explore = perf.explore
    private val _hints = MutableStateFlow<PlanHints?>(null)
    val hints: StateFlow<PlanHints?> = _hints.asStateFlow()
    init { refresh() }
    fun refresh() = viewModelScope.launch { _hints.value = runCatching { perf.hints(sites.activeId.value) }.getOrNull() }
    fun setExplore(v: Int) { perf.setExplore(v); refresh() }
}

/** حلقة الأداء: ما الذي ينجح ويوجّه التوليد، وما نسبة الاستكشاف الحر. */
@Composable
fun PerformancePanel(vm: PerfViewModel = hiltViewModel()) {
    val c = AppTheme.colors
    val h by vm.hints.collectAsStateWithLifecycle()
    val explore by vm.explore.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 110.dp)) {
        item {
            PGroup {
                Column(Modifier.padding(14.dp)) {
                    Text("كيف تعمل", style = MaterialTheme.typography.titleMedium, color = c.text)
                    Text("تجمع درجتك بالنجوم، وتفاعل بلوسكي المقاس، ودرجة جودة المقال، لكل قسم. ثم تُوجَّه خطة التوليد نحو الأقسام الأنجح، ويبقى جزء استكشافاً حراً كي لا تتكرر المواضيع.",
                        style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
        }
        item { PSection("الأقسام الأنجح") }
        item {
            PGroup {
                val top = h?.top.orEmpty()
                if (top.isEmpty()) PRow("لا بيانات كافية بعد", "قيّم مقالاتك بالنجوم من تفاصيل المقال، ويحتاج كل قسم مقالين على الأقل", chevron = false)
                top.forEachIndexed { i, s -> if (i > 0) PDivider(); PRow(s.label, "${s.n.toString().ltr()} مقال", trail = { PRing(s.score.toFloat(), 34.dp, 3.dp, c.ok, "${(s.score * 100).toInt()}") }, chevron = false) }
            }
        }
        val weak = h?.weak.orEmpty()
        if (weak.isNotEmpty()) {
            item { PSection("أقسام يُقلَّل منها") }
            item { PGroup { weak.forEachIndexed { i, s -> if (i > 0) PDivider(); PRow(s.label, "${s.n.toString().ltr()} مقال", trail = { PRing(s.score.toFloat(), 34.dp, 3.dp, c.red, "${(s.score * 100).toInt()}") }, chevron = false) } } }
        }
        item { PSection("الاستكشاف الحر") }
        item {
            PGroup {
                Column(Modifier.padding(14.dp)) {
                    Text("نسبة المواضيع خارج الأقسام الأنجح: ${explore.toString().ltr()}%", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    VSpace(8)
                    val opts = listOf(10, 20, 30, 50)
                    PSeg(opts.map { "$it%" }, opts.indexOf(explore).coerceAtLeast(0)) { vm.setExplore(opts[it]) }
                }
            }
        }
    }
}
