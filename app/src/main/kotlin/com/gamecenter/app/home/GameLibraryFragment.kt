package com.gamecenter.app.home

import android.content.res.Configuration
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.gamecenter.app.R
import com.gamecenter.app.MainActivity
import com.gamecenter.app.games.GameRegistry
import com.gamecenter.app.games.RecentGamesManager
import com.gamecenter.app.games.StatsActivity
import com.gamecenter.app.games.achievement.AchievementCenterActivity
import com.gamecenter.app.games.achievement.DailyChallengeManager
import com.gamecenter.app.games.achievement.StreakTracker
import com.gamecenter.app.games.ui.GameLauncherHelper as Launcher
import com.gamecenter.app.modules.ModuleStoreActivity
import com.gamecenter.app.settings.AppSettingsDialog
import com.gamecenter.app.ui.GameDetailBottomSheet
import com.gamecenter.app.ui.GameLongPressMenu
import com.gamecenter.app.ui.SearchHistoryManager
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * 游戏库主页（docs/游戏中心主页面重做执行计划_2026-08-30.md）：
 * 顶栏（标题/设置/溢出）→ 搜索（含历史）→ 筛选 → 单一 RecyclerView（继续/最近/全部游戏）。
 * 数据经 GameHomeViewModel（真源聚合），颜色经 GameHomeThemeResolver（用户 Scheme）。
 */
class GameLibraryFragment : Fragment(), GameHomeAdapter.Callbacks {

    private val viewModel: GameHomeViewModel by viewModels()
    private var adapter: GameHomeAdapter? = null
    private var layoutManager: GridLayoutManager? = null
    private lateinit var homeLayoutPrefs: HomeLayoutPreferences

    private lateinit var root: View
    private lateinit var searchInput: EditText
    private lateinit var chipGroup: ChipGroup
    private lateinit var searchHistorySection: View
    private lateinit var searchHistoryChips: ChipGroup
    private lateinit var recyclerView: RecyclerView

    /** 程序化 setText 时抑制 TextWatcher 回环（filters observer ↔ setQuery） */
    private var suppressSearchWatcher = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        root = inflater.inflate(R.layout.fragment_game_library, container, false)
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        searchInput = view.findViewById(R.id.et_game_library_search)
        chipGroup = view.findViewById(R.id.chip_group_game_filters)
        searchHistorySection = view.findViewById(R.id.search_history_section)
        searchHistoryChips = view.findViewById(R.id.chip_group_search_history)
        homeLayoutPrefs = HomeLayoutPreferences(requireContext())
        recyclerView = view.findViewById(R.id.rv_game_library)

        adapter = GameHomeAdapter(
            iconLoader = ::loadIcon,
            nameLoader = { entry ->
                com.gamecenter.app.home.GameDisplayNames.gameName(requireContext(), entry)
            },
            callbacks = this
        )
        layoutManager = GridLayoutManager(requireContext(), currentSpanCount()).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    val item = adapter?.currentList?.getOrNull(position) ?: return 1
                    return GameHomeLayoutPolicy.spanSizeFor(item, currentSpanCount())
                }
            }
        }
        recyclerView.layoutManager = layoutManager
        recyclerView.adapter = adapter

        view.findViewById<ImageButton>(R.id.btn_game_library_settings).setOnClickListener {
            AppSettingsDialog(this, { (activity as? MainActivity)?.checkUpdate(true) }, null).show()
        }
        view.findViewById<ImageButton>(R.id.btn_game_library_overflow).setOnClickListener { anchor ->
            showOverflowMenu(anchor)
        }

        searchInput.setOnFocusChangeListener { _, hasFocus -> updateSearchHistoryVisibility(hasFocus) }
        searchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) {
                if (suppressSearchWatcher) return
                viewModel.setQuery(s?.toString() ?: "")
                updateSearchHistoryVisibility(searchInput.hasFocus())
            }
        })
        // IME 搜索键：关键词记入历史（与旧 GamesFragment 行为一致）
        searchInput.setOnEditorActionListener { tv, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                val kw = tv?.text?.toString()?.trim() ?: ""
                if (kw.isNotEmpty()) SearchHistoryManager.getInstance(requireContext()).add(kw)
                refreshSearchHistoryChips()
            }
            false
        }
        view.findViewById<TextView>(R.id.btn_search_history_clear).setOnClickListener {
            SearchHistoryManager.getInstance(requireContext()).clear()
            refreshSearchHistoryChips()
            updateSearchHistoryVisibility(searchInput.hasFocus())
            Toast.makeText(requireContext(), R.string.search_history_cleared, Toast.LENGTH_SHORT).show()
        }
        refreshSearchHistoryChips()

        viewModel.filters.observe(viewLifecycleOwner) { filters ->
            // 仅在内容不同时回写，且抑制 watcher 回环（否则 setText→watcher→setQuery→observe 死循环 ANR）
            if (searchInput.text?.toString() != filters.query) {
                suppressSearchWatcher = true
                searchInput.setText(filters.query)
                searchInput.setSelection(filters.query.length)
                suppressSearchWatcher = false
            }
        }
        viewModel.uiState.observe(viewLifecycleOwner) { state ->
            renderChips(state)
            applyPalette()
            val displayedItems = if (homeLayoutPrefs.showSectionHeaders()) {
                state.items
            } else {
                state.items.filterNot { it is GameHomeItem.SectionHeader }
            }
            adapter?.submitList(displayedItems)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        layoutManager?.spanCount = currentSpanCount()
    }

    /** 自适应列数（Gap 1）：宽度 + fontScale 由 LayoutPolicy 统一决策。 */
    private fun currentSpanCount(): Int {
        val autoSpan = GameHomeLayoutPolicy.spanCount(
            (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt(),
            resources.configuration.fontScale
        )
        return if (::homeLayoutPrefs.isInitialized) {
            homeLayoutPrefs.resolveSpanCount(autoSpan)
        } else {
            autoSpan
        }
    }

    /** 搜索历史显隐：聚焦且输入为空且有历史时展开（§4.2）。 */
    private fun updateSearchHistoryVisibility(searchFocused: Boolean) {
        val history = SearchHistoryManager.getInstance(requireContext()).getHistory()
        val show = searchFocused &&
            searchInput.text?.toString().isNullOrEmpty() &&
            history.isNotEmpty()
        searchHistorySection.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun refreshSearchHistoryChips() {
        val history = SearchHistoryManager.getInstance(requireContext()).getHistory()
        searchHistoryChips.removeAllViews()
        history.forEach { kw ->
            val chip = Chip(requireContext()).apply {
                text = kw
                isClickable = true
                chipStrokeWidth = 0f
                setOnClickListener {
                    searchInput.setText(kw)
                    searchInput.setSelection(kw.length)
                    updateSearchHistoryVisibility(searchInput.hasFocus())
                }
            }
            searchHistoryChips.addView(chip)
        }
    }

    override fun onResume() {
        super.onResume()
        // §4.2：模块安装返回后先注册已安装模块，再刷新游戏库
        com.gamecenter.app.modules.ModuleManager
            .registerInstalledGameModules(requireContext())
        viewModel.refresh() // 筛选与滚动由 ViewModel/SavedState 恢复
    }

    // ===== GameHomeAdapter.Callbacks =====

    override fun onContinue(entry: GameRegistry.Entry) = launchGame(entry)

    override fun onRecent(entry: GameRegistry.Entry) = launchGame(entry)

    override fun onTileClick(entry: GameRegistry.Entry) {
        if (com.gamecenter.app.BuildConfig.GAME_DETAIL_SHEET) {
            GameDetailBottomSheet(
                entry,
                { e -> launchGame(e) },
                { viewModel.refresh() },
                { _, _ -> viewModel.refresh() }
            ).show(childFragmentManager, "GameDetailBottomSheet")
        } else {
            launchGame(entry)
        }
    }

    override fun onTileLongPress(entry: GameRegistry.Entry, anchor: View) {
        GameLongPressMenu.show(requireContext(), anchor, entry) { viewModel.refresh() }
    }

    override fun onEmptyAction() {
        // 空状态动作按文案分发：浏览模块商店 / 清除搜索
        val state = viewModel.uiState.value ?: return
        val empty = state.items.filterIsInstance<GameHomeItem.EmptyState>()
            .firstOrNull() ?: return
        when (empty.message) {
            getString(R.string.game_library_empty) ->
                startActivity(android.content.Intent(requireContext(), ModuleStoreActivity::class.java))
            getString(R.string.game_library_no_search_results) -> {
                suppressSearchWatcher = true
                searchInput.setText("")
                suppressSearchWatcher = false
                viewModel.setQuery("")
            }
        }
    }

    override fun onToggleRecentExpanded() = viewModel.toggleRecentExpanded()

    // ===== 内部 =====

    /** 统一启动入口（数据推进链与旧 GamesFragment 完全一致）。 */
    private fun launchGame(entry: GameRegistry.Entry) {
        val ctx = requireContext()
        RecentGamesManager.getInstance(ctx).recordPlay(entry.id)
        StreakTracker.getInstance(ctx).recordActivity()
        DailyChallengeManager.getInstance(ctx).recordGamePlayed(entry.id, false)
        val ok = Launcher.launchGameWithDialog(ctx, entry.id)
        if (!ok) {
            Toast.makeText(
                ctx,
                getString(R.string.error_game_launch_failed_format, entry.name),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun renderChips(state: GameHomeUiState) {
        chipGroup.removeAllViews()
        state.categories.forEach { cat ->
            val chip = Chip(requireContext()).apply {
                text = cat.name
                isCheckable = true
                isChecked = cat.selected
                chipStrokeWidth = 0f
            }
            chip.setOnCheckedChangeListener { _, checked ->
                if (checked) viewModel.setCategory(cat.key)
            }
            chipGroup.addView(chip)
        }
        val fav = Chip(requireContext()).apply {
            text = getString(R.string.game_library_favorites_filter)
            isCheckable = true
            isChecked = state.filters.favoritesOnly
            chipStrokeWidth = 0f
        }
        fav.setOnCheckedChangeListener { _, checked ->
            viewModel.setFavoritesOnly(checked)
        }
        chipGroup.addView(fav)
        applyPaletteToChips()
    }

    private fun applyPaletteToChips() {
        val palette = currentPalette() ?: return
        for (i in 0 until chipGroup.childCount) {
            val chip = chipGroup.getChildAt(i) as? Chip ?: continue
            val selected = chip.isChecked
            chip.chipBackgroundColor = android.content.res.ColorStateList.valueOf(
                if (selected) palette.primary else palette.surfaceVariant
            )
            chip.setTextColor(
                if (selected) palette.onPrimary else palette.onSurfaceVariant
            )
        }
    }

    private fun currentPalette(): GameHomeThemeResolver.GameHomePalette? {
        val index = com.gamecenter.app.SettingsManager.getInstance(requireContext())
            .getColorSchemeIndex()
        val scheme = com.gamecenter.app.ColorSchemeManager.getScheme(index)
        val isDark = (resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return GameHomeThemeResolver.resolve(scheme, isDark)
    }

    private fun applyPalette() {
        val p = currentPalette() ?: return
        root.setBackgroundColor(p.background)
        root.findViewById<TextView>(R.id.tv_game_library_title)?.setTextColor(p.onSurface)
        root.findViewById<View>(R.id.game_library_toolbar)?.setBackgroundColor(p.surface)
        searchInput.setBackgroundColor(p.surfaceVariant)
        searchInput.setTextColor(p.onSurface)
        searchInput.setHintTextColor(p.onSurfaceVariant)
        adapter?.setPalette(p)
        applyPaletteToChips()
    }

    private fun showOverflowMenu(anchor: View) {
        val popup = PopupMenu(requireContext(), anchor)
        popup.menu.add(0, 1, 0, getString(R.string.module_store))
        popup.menu.add(0, 2, 1, getString(R.string.game_statistics))
        popup.menu.add(0, 3, 2, getString(R.string.profile_my_achievements))
        popup.menu.add(0, 4, 3, getString(R.string.nav_wrongbook))
        popup.menu.add(0, 5, 4, "首页布局")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> startActivity(
                    android.content.Intent(requireContext(), ModuleStoreActivity::class.java)
                )
                2 -> startActivity(
                    android.content.Intent(requireContext(), StatsActivity::class.java)
                )
                3 -> startActivity(
                    android.content.Intent(requireContext(), AchievementCenterActivity::class.java)
                )
                4 -> (activity as? MainActivity)?.openModuleFromMenu("wrongbook")
                5 -> showHomeLayoutDialog()
            }
            true
        }
        popup.show()
    }

    private fun showHomeLayoutDialog() {
        val ctx = context ?: return
        val currentCols = homeLayoutPrefs.gridColumns()
        val colLabels = arrayOf("自动列数", "2 列", "3 列", "4 列")
        val colValues = intArrayOf(HomeLayoutPreferences.COLUMNS_AUTO, 2, 3, 4)
        val checkedIndex = colValues.indexOf(currentCols).coerceAtLeast(0)
        var selectedCols = colValues[checkedIndex]
        val headersLabel = if (homeLayoutPrefs.showSectionHeaders()) "隐藏分区标题" else "显示分区标题"
        AlertDialog.Builder(ctx)
            .setTitle("首页布局自定义")
            .setSingleChoiceItems(colLabels, checkedIndex) { _, which ->
                selectedCols = colValues[which]
            }
            .setNeutralButton(headersLabel) { _, _ ->
                homeLayoutPrefs.setShowSectionHeaders(!homeLayoutPrefs.showSectionHeaders())
                viewModel.uiState.value?.let { state ->
                    val items = if (homeLayoutPrefs.showSectionHeaders()) state.items
                    else state.items.filterNot { it is GameHomeItem.SectionHeader }
                    adapter?.submitList(items)
                }
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                homeLayoutPrefs.setGridColumns(selectedCols)
                layoutManager?.spanCount = currentSpanCount()
                adapter?.notifyDataSetChanged()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun loadIcon(entry: GameRegistry.Entry) = runCatching {
        if (entry.iconRes != 0) ContextCompat.getDrawable(requireContext(), entry.iconRes)
        else null
    }.getOrNull() ?: runCatching {
        requireContext().applicationInfo.loadIcon(requireContext().packageManager)
    }.getOrNull()
}
