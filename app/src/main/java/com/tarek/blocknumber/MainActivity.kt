package com.tarek.blocknumber

import android.Manifest
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.tarek.blocknumber.databinding.ActivityMainBinding
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: Prefs
    private lateinit var logStore: BlockedCallStore
    private lateinit var blacklistStore: BlacklistStore
    private lateinit var whitelistStore: WhitelistStore
    private lateinit var spamDb: SpamDbStore

    private lateinit var rulesAdapter: RuleAdapter
    private lateinit var logAdapter: BlockedCallAdapter

    private var clearLogMenuItem: MenuItem? = null
    private var currentNavId: Int = R.id.nav_home
    private var activeListSubTab: Int = SUBTAB_BLACKLIST
    private var activeLogFilter: String = FILTER_ALL
    private var suppressToggleCallbacks = false
    private var onboardingDialog: androidx.appcompat.app.AlertDialog? = null
    private var onboardingView: View? = null
    private var pendingUpdateFile: java.io.File? = null

    private val roleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            refreshAll()
            updateOnboardingState()
        }

    private val permissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshAll()
            updateOnboardingState()
        }

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) exportBackupTo(uri)
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importBackupFrom(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val activeLocale = resources.configuration.locales[0] ?: Locale.getDefault()
        window.decorView.layoutDirection =
            android.text.TextUtils.getLayoutDirectionFromLocale(activeLocale)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = Prefs(this)
        logStore = BlockedCallStore.getInstance(this)
        blacklistStore = BlacklistStore.getInstance(this)
        whitelistStore = WhitelistStore.getInstance(this)
        spamDb = SpamDbStore.getInstance(this)

        applyEdgeToEdgeInsets()
        setupToolbar()
        setupNavigation()
        setupHomeControls()
        setupListsPage()
        setupLogPage()
        setupSettingsPage()

        if (savedInstanceState != null) {
            currentNavId = savedInstanceState.getInt(STATE_NAV_ID, R.id.nav_home)
            activeListSubTab = savedInstanceState.getInt(STATE_LIST_SUBTAB, SUBTAB_BLACKLIST)
            binding.bottomNav.selectedItemId = currentNavId
        } else {
            showPage(currentNavId)
        }

        if (!prefs.languageChosen) {
            showLanguagePickerDialog()
        } else {
            maybeShowOnboarding()
        }
    }

    private fun maybeShowOnboarding() {
        if (!prefs.onboardingDone && (!hasScreeningRole() || !hasPermission(Manifest.permission.READ_CONTACTS))) {
            showOnboardingDialog()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_NAV_ID, currentNavId)
        outState.putInt(STATE_LIST_SUBTAB, activeListSubTab)
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
        updateOnboardingState()
    }

    private fun refreshAll() {
        updateHomeStatus()
        updateStats()
        syncModeAndRuleControls()
        updateScheduleUi()
        refreshRulesList()
        refreshLogList()
        updateDbStatus()
        populateSimSwitches()
        updateFabVisibility()
    }

    // --------------------------------------------------------- Insets & Nav

    private fun applyEdgeToEdgeInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootCoordinator) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.appBar.updatePadding(top = sysBars.top)
            binding.bottomNavWrapper.updatePadding(bottom = sysBars.bottom)
            insets
        }
    }

    private fun setupToolbar() {
        clearLogMenuItem = binding.toolbar.menu.add(getString(R.string.clear_log)).apply {
            setIcon(R.drawable.ic_delete)
            setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            isVisible = false
            setOnMenuItemClickListener {
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle(R.string.clear_log)
                    .setMessage(R.string.clear_log_confirm)
                    .setPositiveButton(R.string.clear_log) { _, _ ->
                        logStore.clear()
                        refreshLogList()
                        updateStats()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
                true
            }
        }
    }

    private fun setupNavigation() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            currentNavId = item.itemId
            showPage(item.itemId)
            true
        }
    }

    private fun showPage(navId: Int) {
        binding.pageHome.root.visibility = if (navId == R.id.nav_home) View.VISIBLE else View.GONE
        binding.pageLists.root.visibility = if (navId == R.id.nav_lists) View.VISIBLE else View.GONE
        binding.pageLog.root.visibility = if (navId == R.id.nav_log) View.VISIBLE else View.GONE
        binding.pageSettings.root.visibility = if (navId == R.id.nav_settings) View.VISIBLE else View.GONE
        clearLogMenuItem?.isVisible = navId == R.id.nav_log
        updateFabVisibility()
    }

    private fun updateFabVisibility() {
        val show = currentNavId == R.id.nav_lists && activeListSubTab != SUBTAB_SIMULATOR
        if (show) binding.addRuleFab.show() else binding.addRuleFab.hide()
    }

    // ------------------------------------------------------------- Home Page

    private fun setupHomeControls() {
        val home = binding.pageHome

        home.masterToggleButton.setOnClickListener {
            prefs.blockingEnabled = !prefs.blockingEnabled
            updateHomeStatus()
        }

        val openLog = View.OnClickListener {
            binding.bottomNav.selectedItemId = R.id.nav_log
        }
        home.statTodayCard.setOnClickListener(openLog)
        home.statWeekCard.setOnClickListener(openLog)
        home.statTotalCard.setOnClickListener(openLog)

        home.modeToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (suppressToggleCallbacks || !isChecked) return@addOnButtonCheckedListener
            val mode = when (checkedId) {
                R.id.btnModeStrict -> ProtectionMode.STRICT
                R.id.btnModeSmart -> ProtectionMode.SMART
                R.id.btnModeBlacklist -> ProtectionMode.BLACKLIST_ONLY
                else -> return@addOnButtonCheckedListener
            }
            prefs.applyProtectionMode(mode)
            syncModeAndRuleControls()
            updateHomeStatus()
        }

        home.unknownSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressToggleCallbacks) return@setOnCheckedChangeListener
            prefs.blockUnknown = checked
            syncModeAndRuleControls()
            updateHomeStatus()
        }
        home.hiddenSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressToggleCallbacks) return@setOnCheckedChangeListener
            prefs.blockHidden = checked
            syncModeAndRuleControls()
            updateHomeStatus()
        }
        home.ratingSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressToggleCallbacks) return@setOnCheckedChangeListener
            prefs.blockByRating = checked
            syncModeAndRuleControls()
            updateHomeStatus()
        }

        home.scheduleSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressToggleCallbacks) return@setOnCheckedChangeListener
            prefs.scheduleEnabled = checked
            updateScheduleUi()
            updateHomeStatus()
        }

        home.scheduleStartBtn.setOnClickListener {
            pickTime(prefs.scheduleStartMinutes, R.string.schedule_from) { minutes ->
                prefs.scheduleStartMinutes = minutes
                updateScheduleUi()
                updateHomeStatus()
            }
        }
        home.scheduleEndBtn.setOnClickListener {
            pickTime(prefs.scheduleEndMinutes, R.string.schedule_to) { minutes ->
                prefs.scheduleEndMinutes = minutes
                updateScheduleUi()
                updateHomeStatus()
            }
        }
    }

    private fun pickTime(initialMinutes: Int, titleRes: Int, onPicked: (Int) -> Unit) {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(initialMinutes / 60)
            .setMinute(initialMinutes % 60)
            .setTitleText(titleRes)
            .build()
        picker.addOnPositiveButtonClickListener {
            onPicked(picker.hour * 60 + picker.minute)
        }
        picker.show(supportFragmentManager, "hush_time_picker")
    }

    private fun syncModeAndRuleControls() {
        val home = binding.pageHome
        suppressToggleCallbacks = true

        home.unknownSwitch.isChecked = prefs.blockUnknown
        home.hiddenSwitch.isChecked = prefs.blockHidden
        home.ratingSwitch.isChecked = prefs.blockByRating
        home.scheduleSwitch.isChecked = prefs.scheduleEnabled

        when (prefs.protectionMode) {
            ProtectionMode.STRICT -> {
                home.modeToggleGroup.check(R.id.btnModeStrict)
                home.modeDescText.setText(R.string.mode_strict_desc)
            }
            ProtectionMode.SMART -> {
                home.modeToggleGroup.check(R.id.btnModeSmart)
                home.modeDescText.setText(R.string.mode_smart_desc)
            }
            ProtectionMode.BLACKLIST_ONLY -> {
                home.modeToggleGroup.check(R.id.btnModeBlacklist)
                home.modeDescText.setText(R.string.mode_blacklist_desc)
            }
            ProtectionMode.CUSTOM -> {
                home.modeToggleGroup.clearChecked()
                home.modeDescText.setText(R.string.mode_custom_desc)
            }
        }

        suppressToggleCallbacks = false
    }

    private fun updateScheduleUi() {
        val home = binding.pageHome
        home.scheduleStartText.text = formatMinutes(prefs.scheduleStartMinutes)
        home.scheduleEndText.text = formatMinutes(prefs.scheduleEndMinutes)
        val alpha = if (prefs.scheduleEnabled) 1f else 0.5f
        home.scheduleStartBtn.alpha = alpha
        home.scheduleEndBtn.alpha = alpha
        home.scheduleStartBtn.isEnabled = prefs.scheduleEnabled
        home.scheduleEndBtn.isEnabled = prefs.scheduleEnabled

        val quietNow = prefs.scheduleEnabled && ScreeningEngine.isScheduleActive(
            currentMinutesOfDay(), prefs.scheduleStartMinutes, prefs.scheduleEndMinutes
        )
        home.scheduleActiveBadge.visibility = if (quietNow) View.VISIBLE else View.GONE
    }

    private fun updateHomeStatus() {
        val home = binding.pageHome
        val hasRole = hasScreeningRole()
        val hasContacts = hasPermission(Manifest.permission.READ_CONTACTS)
        val enabled = prefs.blockingEnabled
        val quietNow = enabled && prefs.scheduleEnabled && ScreeningEngine.isScheduleActive(
            currentMinutesOfDay(), prefs.scheduleStartMinutes, prefs.scheduleEndMinutes
        )

        val modeName = when (prefs.protectionMode) {
            ProtectionMode.STRICT -> getString(R.string.mode_strict)
            ProtectionMode.SMART -> getString(R.string.mode_smart)
            ProtectionMode.BLACKLIST_ONLY -> getString(R.string.mode_blacklist)
            ProtectionMode.CUSTOM -> getString(R.string.mode_custom)
        }

        when {
            !hasRole -> {
                home.heroBgContainer.setBackgroundResource(R.drawable.bg_hero_error)
                home.shieldBadge.setBackgroundResource(R.drawable.bg_badge_orange)
                home.statusIcon.setImageResource(R.drawable.ic_warning)
                ImageViewCompat.setImageTintList(
                    home.statusIcon, ColorStateList.valueOf(colorOf(R.color.accent_orange))
                )
                home.statusTitle.setText(R.string.status_setup_title)
                home.statusText.setText(R.string.status_no_role)
                home.setupActionButton.visibility = View.VISIBLE
                home.setupActionButton.setText(R.string.grant_role)
                home.setupActionButton.setOnClickListener { requestScreeningRole() }
                home.masterToggleButton.visibility = View.GONE
            }
            !hasContacts -> {
                home.heroBgContainer.setBackgroundResource(R.drawable.bg_hero_error)
                home.shieldBadge.setBackgroundResource(R.drawable.bg_badge_orange)
                home.statusIcon.setImageResource(R.drawable.ic_warning)
                ImageViewCompat.setImageTintList(
                    home.statusIcon, ColorStateList.valueOf(colorOf(R.color.accent_orange))
                )
                home.statusTitle.setText(R.string.status_setup_title)
                home.statusText.setText(R.string.status_no_contacts)
                home.setupActionButton.visibility = View.VISIBLE
                home.setupActionButton.setText(R.string.grant_contacts)
                home.setupActionButton.setOnClickListener {
                    permissionsLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
                }
                home.masterToggleButton.visibility = View.VISIBLE
            }
            enabled -> {
                home.heroBgContainer.setBackgroundResource(R.drawable.bg_hero_active)
                home.shieldBadge.setBackgroundResource(R.drawable.bg_badge_teal)
                home.statusIcon.setImageResource(R.drawable.ic_hush_shield)
                ImageViewCompat.setImageTintList(home.statusIcon, null)
                home.statusTitle.setText(R.string.status_active_title)
                home.statusText.text = if (quietNow) {
                    getString(R.string.status_active_quiet)
                } else {
                    getString(R.string.status_active, modeName)
                }
                home.setupActionButton.visibility = View.GONE
                home.masterToggleButton.visibility = View.VISIBLE
                home.masterToggleButton.setText(R.string.pause_blocking)
                home.masterToggleButton.backgroundTintList =
                    ColorStateList.valueOf(colorOf(R.color.accent_teal_solid))
                home.masterToggleButton.setTextColor(colorOf(R.color.text_on_teal))
            }
            else -> {
                home.heroBgContainer.setBackgroundResource(R.drawable.bg_hero_paused)
                home.shieldBadge.setBackgroundResource(R.drawable.bg_badge_gold)
                home.statusIcon.setImageResource(R.drawable.ic_shield)
                ImageViewCompat.setImageTintList(
                    home.statusIcon, ColorStateList.valueOf(colorOf(R.color.text_secondary))
                )
                home.statusTitle.setText(R.string.status_paused_title)
                home.statusText.setText(R.string.status_paused)
                home.setupActionButton.visibility = View.GONE
                home.masterToggleButton.visibility = View.VISIBLE
                home.masterToggleButton.setText(R.string.resume_blocking)
                home.masterToggleButton.backgroundTintList =
                    ColorStateList.valueOf(colorOf(R.color.accent_orange))
                home.masterToggleButton.setTextColor(colorOf(R.color.text_on_accent))
            }
        }
    }

    private fun updateStats() {
        val stats = logStore.getStats()
        binding.pageHome.statTodayValue.text = stats.today.toString()
        binding.pageHome.statWeekValue.text = stats.thisWeek.toString()
        binding.pageHome.statTotalValue.text = stats.total.toString()
    }

    // ------------------------------------------------------------ Lists Page

    private fun setupListsPage() {
        val lists = binding.pageLists

        rulesAdapter = RuleAdapter(
            onEdit = { entry -> showRuleDialog(isWhitelist = activeListSubTab == SUBTAB_WHITELIST, editing = entry, prefill = null) },
            onDelete = { entry -> deleteRuleWithUndo(entry) }
        )
        lists.rulesList.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = rulesAdapter
        }

        lists.listsToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            activeListSubTab = when (checkedId) {
                R.id.btnTabWhitelist -> SUBTAB_WHITELIST
                R.id.btnTabSimulator -> SUBTAB_SIMULATOR
                else -> SUBTAB_BLACKLIST
            }
            applyListSubTab()
        }

        lists.rulesSearchInput.doAfterTextChanged { refreshRulesList() }

        binding.addRuleFab.setOnClickListener {
            showRuleDialog(
                isWhitelist = activeListSubTab == SUBTAB_WHITELIST,
                editing = null,
                prefill = null
            )
        }

        lists.simulatorTestButton.setOnClickListener { runSimulator() }
        lists.listsToggleGroup.check(
            when (activeListSubTab) {
                SUBTAB_WHITELIST -> R.id.btnTabWhitelist
                SUBTAB_SIMULATOR -> R.id.btnTabSimulator
                else -> R.id.btnTabBlacklist
            }
        )
        applyListSubTab()
    }

    private fun applyListSubTab() {
        val lists = binding.pageLists
        val isSimulator = activeListSubTab == SUBTAB_SIMULATOR
        lists.rulesContainer.visibility = if (isSimulator) View.GONE else View.VISIBLE
        lists.simulatorContainer.visibility = if (isSimulator) View.VISIBLE else View.GONE
        updateFabVisibility()
        if (!isSimulator) refreshRulesList()
    }

    private fun refreshRulesList() {
        val lists = binding.pageLists
        val query = lists.rulesSearchInput.text?.toString()?.trim().orEmpty().lowercase()
        val isWhitelist = activeListSubTab == SUBTAB_WHITELIST

        val allItems: List<RuleRow> = if (isWhitelist) {
            whitelistStore.getAll().map { RuleRow(it.id, it.pattern, it.label, true) }
        } else {
            blacklistStore.getAll().map { RuleRow(it.id, it.pattern, it.label, false) }
        }

        val filtered = if (query.isEmpty()) allItems else {
            allItems.filter {
                it.pattern.lowercase().contains(query) || it.label.lowercase().contains(query)
            }
        }

        rulesAdapter.submit(filtered)
        lists.rulesCountBadge.text = getString(R.string.rules_count, allItems.size)
        lists.rulesCountBadge.setBackgroundResource(
            if (isWhitelist) R.drawable.bg_badge_teal else R.drawable.bg_badge_orange
        )
        lists.rulesCountBadge.setTextColor(
            colorOf(if (isWhitelist) R.color.accent_teal else R.color.accent_orange)
        )

        lists.rulesEmpty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        lists.rulesEmptyIcon.setImageResource(if (isWhitelist) R.drawable.ic_whitelist else R.drawable.ic_block)
        ImageViewCompat.setImageTintList(
            lists.rulesEmptyIcon,
            ColorStateList.valueOf(colorOf(if (isWhitelist) R.color.accent_teal else R.color.accent_orange))
        )
        lists.rulesEmptyText.setText(if (isWhitelist) R.string.whitelist_empty else R.string.blacklist_empty)
    }

    private fun deleteRuleWithUndo(row: RuleRow) {
        if (row.isWhitelist) {
            whitelistStore.remove(row.id)
        } else {
            blacklistStore.remove(row.id)
        }
        refreshRulesList()
        Snackbar.make(binding.bottomNavWrapper, R.string.rule_deleted, Snackbar.LENGTH_LONG)
            .setAnchorView(binding.bottomNavWrapper)
            .setAction(R.string.undo) {
                if (row.isWhitelist) whitelistStore.add(row.pattern, row.label)
                else blacklistStore.add(row.pattern, row.label)
                refreshRulesList()
            }
            .show()
    }

    private fun showRuleDialog(isWhitelist: Boolean, editing: RuleRow?, prefill: String?) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_rule, null)
        val patternInput = view.findViewById<TextInputEditText>(R.id.inputPattern)
        val labelInput = view.findViewById<TextInputEditText>(R.id.inputLabel)

        editing?.let {
            patternInput.setText(it.pattern)
            labelInput.setText(it.label)
        } ?: prefill?.let {
            patternInput.setText(NumberUtils.normalize(it))
        }

        view.findViewById<Chip>(R.id.chipPrefixSy).setOnClickListener { patternInput.setText("+963*") }
        view.findViewById<Chip>(R.id.chipPrefixSa).setOnClickListener { patternInput.setText("+9665*") }
        view.findViewById<Chip>(R.id.chipPrefixIntl).setOnClickListener { patternInput.setText("+*") }

        val titleRes = when {
            isWhitelist && editing != null -> R.string.edit_whitelist_title
            isWhitelist -> R.string.add_whitelist_title
            editing != null -> R.string.edit_blacklist_title
            else -> R.string.add_blacklist_title
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(titleRes)
            .setView(view)
            .setPositiveButton(if (editing != null) R.string.save else R.string.add) { _, _ ->
                val pattern = NumberUtils.normalizePattern(patternInput.text?.toString().orEmpty())
                val label = labelInput.text?.toString().orEmpty()
                if (pattern.isEmpty()) return@setPositiveButton

                val msgRes = if (editing != null) {
                    val ok = if (isWhitelist) whitelistStore.update(editing.id, pattern, label)
                    else blacklistStore.update(editing.id, pattern, label)
                    if (ok) R.string.rule_updated
                    else if (isWhitelist) R.string.already_in_whitelist else R.string.already_in_blacklist
                } else {
                    val added = if (isWhitelist) whitelistStore.add(pattern, label)
                    else blacklistStore.add(pattern, label)
                    if (added) {
                        if (isWhitelist) R.string.added_to_whitelist else R.string.added_to_blacklist
                    } else {
                        if (isWhitelist) R.string.already_in_whitelist else R.string.already_in_blacklist
                    }
                }
                snack(getString(msgRes))
                refreshRulesList()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun runSimulator() {
        val lists = binding.pageLists
        val rawNumber = lists.simulatorNumberInput.text?.toString()?.trim().orEmpty()
        val hasContactsPerm = hasPermission(Manifest.permission.READ_CONTACTS)
        val inContacts = if (rawNumber.isNotBlank() && hasContactsPerm) isInContacts(rawNumber) else false
        val wlMatch = if (rawNumber.isNotBlank()) whitelistStore.findMatch(rawNumber) else null
        val blMatch = if (rawNumber.isNotBlank()) blacklistStore.findMatch(rawNumber) else null
        val spam = if (rawNumber.isNotBlank()) {
            try { spamDb.lookup(rawNumber) } catch (_: Exception) { null }
        } else null
        val isRepeat = if (rawNumber.isNotBlank() && prefs.repeatCallerBypass) {
            RecentCallTracker.isRepeatCall(rawNumber, System.currentTimeMillis(), prefs.repeatCallerWindowMinutes)
        } else false

        val result = ScreeningEngine.evaluate(
            config = prefs.toScreeningConfig(),
            input = CallInput(
                number = rawNumber,
                isIncoming = true,
                simEnabled = true,
                hasContactsPermission = hasContactsPerm,
                isInContacts = inContacts,
                whitelistMatch = wlMatch,
                blacklistMatch = blMatch,
                spamEntry = spam,
                isRepeatCaller = isRepeat,
                nowMinutes = currentMinutesOfDay()
            )
        )

        val blocked = result.decision == DecisionType.BLOCK
        val accent = colorOf(if (blocked) R.color.accent_orange else R.color.accent_teal)
        lists.simulatorResultCard.visibility = View.VISIBLE
        lists.simulatorResultCard.strokeColor = accent
        lists.simResultBadge.setBackgroundResource(
            if (blocked) R.drawable.bg_badge_orange else R.drawable.bg_badge_teal
        )
        lists.simResultIcon.setImageResource(
            when {
                !blocked -> R.drawable.ic_check_circle
                result.action == BlockAction.SILENCE -> R.drawable.ic_silence
                else -> R.drawable.ic_block
            }
        )
        ImageViewCompat.setImageTintList(lists.simResultIcon, ColorStateList.valueOf(accent))
        lists.simResultTitle.setTextColor(accent)
        lists.simResultTitle.setText(
            when {
                !blocked -> R.string.sim_result_allow
                result.action == BlockAction.SILENCE -> R.string.sim_result_silence
                else -> R.string.sim_result_block
            }
        )
        lists.simResultReason.text = when (result.reason) {
            DecisionReason.OUTGOING -> getString(R.string.sim_reason_outgoing)
            DecisionReason.DISABLED -> getString(R.string.sim_reason_disabled)
            DecisionReason.SIM_EXCLUDED -> getString(R.string.sim_reason_sim_excluded)
            DecisionReason.WHITELIST -> getString(R.string.sim_reason_whitelist, result.detail)
            DecisionReason.CONTACTS -> getString(R.string.sim_reason_contacts)
            DecisionReason.BLACKLIST -> getString(R.string.sim_reason_blacklist, result.detail)
            DecisionReason.SPAM -> getString(R.string.sim_reason_spam, result.detail)
            DecisionReason.HIDDEN -> getString(R.string.sim_reason_hidden)
            DecisionReason.NOT_IN_CONTACTS -> getString(R.string.sim_reason_not_in_contacts)
            DecisionReason.REPEAT_CALLER -> getString(R.string.sim_reason_repeat)
            DecisionReason.NO_CONTACTS_PERMISSION -> getString(R.string.sim_reason_no_perm)
            DecisionReason.ALLOWED -> getString(R.string.sim_reason_allowed)
        }
    }

    // -------------------------------------------------------------- Log Page

    private fun setupLogPage() {
        val log = binding.pageLog
        logAdapter = BlockedCallAdapter { item -> showLogActionSheet(item) }
        log.blockedList.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = logAdapter
        }
        log.logSearchInput.doAfterTextChanged { refreshLogList() }
        log.logFilterChips.setOnCheckedStateChangeListener { _, checkedIds ->
            activeLogFilter = when (checkedIds.firstOrNull()) {
                R.id.chipFilterSpam -> BlockedCallStore.REASON_SPAM
                R.id.chipFilterBlacklist -> BlockedCallStore.REASON_BLACKLIST
                R.id.chipFilterContacts -> BlockedCallStore.REASON_NOT_IN_CONTACTS
                R.id.chipFilterHidden -> BlockedCallStore.REASON_HIDDEN
                else -> FILTER_ALL
            }
            refreshLogList()
        }
    }

    private fun refreshLogList() {
        val log = binding.pageLog
        val query = log.logSearchInput.text?.toString()?.trim().orEmpty().lowercase()
        val items = logStore.getAll().filter { item ->
            val matchesFilter = activeLogFilter == FILTER_ALL || item.reason == activeLogFilter
            val matchesQuery = query.isEmpty() ||
                item.number.lowercase().contains(query) ||
                item.detail.lowercase().contains(query)
            matchesFilter && matchesQuery
        }
        logAdapter.submit(items)
        log.logEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showLogActionSheet(item: BlockedCall) {
        val dialog = BottomSheetDialog(this)
        val view = LayoutInflater.from(this).inflate(R.layout.sheet_log_actions, null)
        dialog.setContentView(view)

        view.findViewById<TextView>(R.id.sheetNumber).text = item.number
        val timeText = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(item.timestamp))
        val reason = reasonLabel(item.reason)
        view.findViewById<TextView>(R.id.sheetMeta).text =
            if (item.detail.isNotBlank()) "$reason · ${item.detail} · $timeText" else "$reason · $timeText"

        view.findViewById<MaterialButton>(R.id.actionWhitelist).setOnClickListener {
            dialog.dismiss()
            showRuleDialog(isWhitelist = true, editing = null, prefill = item.number)
        }
        view.findViewById<MaterialButton>(R.id.actionBlacklist).setOnClickListener {
            dialog.dismiss()
            showRuleDialog(isWhitelist = false, editing = null, prefill = item.number)
        }
        view.findViewById<MaterialButton>(R.id.actionCopy).setOnClickListener {
            val cm = getSystemService(ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("number", item.number))
            dialog.dismiss()
            snack(getString(R.string.copied))
        }
        view.findViewById<MaterialButton>(R.id.actionTruecaller).setOnClickListener {
            dialog.dismiss()
            ExternalApps.openTruecaller(this, item.number)
        }
        view.findViewById<MaterialButton>(R.id.actionWhatsApp).setOnClickListener {
            dialog.dismiss()
            ExternalApps.openWhatsApp(this, item.number)
        }
        view.findViewById<MaterialButton>(R.id.actionCall).setOnClickListener {
            dialog.dismiss()
            ExternalApps.openDialer(this, item.number)
        }
        view.findViewById<MaterialButton>(R.id.actionDelete).setOnClickListener {
            dialog.dismiss()
            logStore.delete(item.id)
            refreshLogList()
            updateStats()
            snack(getString(R.string.entry_deleted))
        }

        dialog.show()
    }

    // --------------------------------------------------------- Settings Page

    private fun setupSettingsPage() {
        val s = binding.pageSettings

        // Version label
        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "3.0.0"
        } catch (_: Exception) {
            "3.0.0"
        }
        s.aboutVersionText.text = getString(R.string.version_label, versionName)

        // Block action
        s.blockActionToggle.check(
            if (prefs.blockAction == BlockAction.SILENCE) R.id.btnActionSilence else R.id.btnActionReject
        )
        s.blockActionToggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.blockAction = if (checkedId == R.id.btnActionSilence) BlockAction.SILENCE else BlockAction.REJECT
        }

        s.skipCallLogSwitch.isChecked = prefs.skipCallLog
        s.skipCallLogSwitch.setOnCheckedChangeListener { _, checked -> prefs.skipCallLog = checked }

        s.repeatBypassSwitch.isChecked = prefs.repeatCallerBypass
        s.repeatBypassSwitch.setOnCheckedChangeListener { _, checked -> prefs.repeatCallerBypass = checked }

        s.callerInfoSwitch.isChecked = prefs.notifyCallerInfo
        s.callerInfoSwitch.setOnCheckedChangeListener { _, checked -> prefs.notifyCallerInfo = checked }

        s.notifyBlockedSwitch.isChecked = prefs.notifyBlocked
        s.notifyBlockedSwitch.setOnCheckedChangeListener { _, checked -> prefs.notifyBlocked = checked }

        s.autoUpdateSwitch.isChecked = prefs.autoUpdateDb
        s.autoUpdateSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.autoUpdateDb = checked
            if (checked) SpamDbSyncWorker.schedule(this) else SpamDbSyncWorker.cancel(this)
        }

        s.updateDbButton.setOnClickListener { runDbUpdate(force = true) }
        s.dbUrlButton.setOnClickListener { showDbUrlDialog() }

        s.exportBackupBtn.setOnClickListener {
            val stamp = java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            exportLauncher.launch("hush-backup-$stamp.json")
        }
        s.importBackupBtn.setOnClickListener {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }

        // Theme selector
        s.themeToggleGroup.check(
            when (prefs.themeMode) {
                ThemeMode.LIGHT -> R.id.btnThemeLight
                ThemeMode.SYSTEM -> R.id.btnThemeSystem
                ThemeMode.DARK -> R.id.btnThemeDark
            }
        )
        s.themeToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val mode = when (checkedId) {
                R.id.btnThemeLight -> ThemeMode.LIGHT
                R.id.btnThemeSystem -> ThemeMode.SYSTEM
                else -> ThemeMode.DARK
            }
            if (mode != prefs.themeMode) {
                prefs.themeMode = mode
                HushApp.applyTheme(mode)
            }
        }

        // Language selector
        val currentLocales = AppCompatDelegate.getApplicationLocales()
        val langTag = if (currentLocales.isEmpty) "" else currentLocales[0]?.language.orEmpty()
        s.langToggleGroup.check(
            when (langTag) {
                "ar" -> R.id.btnLangAr
                "en" -> R.id.btnLangEn
                else -> R.id.btnLangSystem
            }
        )
        s.langToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val tag = when (checkedId) {
                R.id.btnLangAr -> "ar"
                R.id.btnLangEn -> "en"
                else -> ""
            }
            val currentTag = AppCompatDelegate.getApplicationLocales().let {
                if (it.isEmpty) "" else it[0]?.language.orEmpty()
            }
            if (tag != currentTag) {
                val list = if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                else LocaleListCompat.forLanguageTags(tag)
                AppCompatDelegate.setApplicationLocales(list)
            }
        }

        s.checkUpdateButton.setOnClickListener {
            val ready = pendingUpdateFile
            if (ready != null && ready.exists()) {
                launchUpdateInstaller(ready)
            } else {
                checkForAppUpdate()
            }
        }

        s.githubButton.setOnClickListener { ExternalApps.openUrl(this, ExternalApps.GITHUB_URL) }
    }

    private fun checkForAppUpdate() {
        val s = binding.pageSettings
        s.checkUpdateButton.isEnabled = false
        s.updateProgress.isIndeterminate = true
        s.updateProgress.visibility = View.VISIBLE
        s.updateStatusText.setText(R.string.update_checking)

        GitHubUpdater.checkAsync(this) { result ->
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                s.checkUpdateButton.isEnabled = true
                s.updateProgress.visibility = View.GONE
                when (result) {
                    is GitHubUpdater.CheckResult.UpToDate -> {
                        val ver = result.currentVersion
                        s.updateStatusText.text = getString(R.string.update_up_to_date, ver)
                        snack(getString(R.string.update_up_to_date, ver))
                    }
                    is GitHubUpdater.CheckResult.Failed -> {
                        s.updateStatusText.text = getString(R.string.update_failed, result.message)
                        snack(getString(R.string.update_failed, result.message))
                    }
                    is GitHubUpdater.CheckResult.UpdateAvailable -> {
                        val rel = result.release
                        val label = rel.versionName.ifBlank { rel.tagName }
                        val sizeMb = if (rel.apkSizeBytes > 0) {
                            String.format(Locale.US, "%.1f MB", rel.apkSizeBytes / (1024.0 * 1024.0))
                        } else ""
                        s.updateStatusText.text = getString(R.string.update_available_status, label, sizeMb)
                        showUpdateDialog(rel, label, sizeMb)
                    }
                }
            }
        }
    }

    private fun showUpdateDialog(release: ReleaseInfo, label: String, sizeMb: String) {
        val msg = buildString {
            if (sizeMb.isNotBlank()) append("APK: $sizeMb\n\n")
            append(release.notes.ifBlank { release.tagName })
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.update_available_title, label))
            .setMessage(msg)
            .setPositiveButton(R.string.update_download_now) { _, _ -> downloadAndInstallUpdate(release) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun downloadAndInstallUpdate(release: ReleaseInfo) {
        val s = binding.pageSettings
        s.checkUpdateButton.isEnabled = false
        s.updateProgress.isIndeterminate = false
        s.updateProgress.progress = 0
        s.updateProgress.visibility = View.VISIBLE
        s.updateStatusText.text = getString(R.string.update_downloading, 0)

        GitHubUpdater.downloadApkAsync(
            context = this,
            apkUrl = release.apkUrl,
            onProgress = { pct ->
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    s.updateProgress.progress = pct
                    s.updateStatusText.text = getString(R.string.update_downloading, pct)
                }
            },
            onDone = { outcome ->
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    s.checkUpdateButton.isEnabled = true
                    s.updateProgress.visibility = View.GONE
                    outcome.onSuccess { file ->
                        pendingUpdateFile = file
                        s.checkUpdateButton.setText(R.string.update_install_ready)
                        launchUpdateInstaller(file)
                    }.onFailure { err ->
                        val msg = err.message ?: "error"
                        s.updateStatusText.text = getString(R.string.update_failed, msg)
                        snack(getString(R.string.update_failed, msg))
                    }
                }
            }
        )
    }

    private fun launchUpdateInstaller(apkFile: java.io.File) {
        val s = binding.pageSettings
        val started = GitHubUpdater.installApk(this, apkFile)
        if (started) {
            s.updateStatusText.setText(R.string.update_installing)
        } else {
            s.updateStatusText.setText(R.string.update_allow_install)
            snack(getString(R.string.update_allow_install))
        }
    }

    private fun showLanguagePickerDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_language_picker, null)
        val dialog = MaterialAlertDialogBuilder(this)
            .setView(view)
            .setCancelable(false)
            .create()

        fun choose(tag: String) {
            prefs.languageChosen = true
            dialog.dismiss()
            val currentTag = AppCompatDelegate.getApplicationLocales().let {
                if (it.isEmpty) "" else it[0]?.language.orEmpty()
            }
            if (currentTag == tag) {
                maybeShowOnboarding()
            } else {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            }
        }

        view.findViewById<View>(R.id.btnPickArabic).setOnClickListener { choose("ar") }
        view.findViewById<View>(R.id.btnPickEnglish).setOnClickListener { choose("en") }
        dialog.show()
    }

    private fun updateDbStatus() {
        val count = try { spamDb.count() } catch (_: Exception) { 0L }
        val version = spamDb.getMeta("db_version")
        binding.pageSettings.dbStatusText.text = if (count > 0 && version != null) {
            getString(R.string.db_status, count, version)
        } else {
            getString(R.string.db_status_empty)
        }
    }

    private fun runDbUpdate(force: Boolean) {
        val s = binding.pageSettings
        s.dbProgress.visibility = View.VISIBLE
        s.updateDbButton.isEnabled = false
        snack(getString(R.string.db_updating))

        SpamDbUpdater.updateAsync(this, force) { result ->
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                s.dbProgress.visibility = View.GONE
                s.updateDbButton.isEnabled = true
                updateDbStatus()
                when (result) {
                    is SpamDbUpdater.Result.Updated ->
                        snack(getString(R.string.db_updated, result.count, result.version))
                    is SpamDbUpdater.Result.UpToDate ->
                        snack(getString(R.string.db_up_to_date))
                    is SpamDbUpdater.Result.Failed ->
                        snack(getString(R.string.db_update_failed, result.message))
                }
            }
        }
    }

    private fun showDbUrlDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_db_url, null)
        val input = view.findViewById<TextInputEditText>(R.id.inputDbUrl)
        input.setText(prefs.spamDbUrl)

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.custom_db_url)
            .setView(view)
            .setPositiveButton(R.string.save) { _, _ ->
                prefs.spamDbUrl = input.text?.toString().orEmpty()
                snack(getString(R.string.db_url_saved))
            }
            .setNeutralButton(R.string.reset_default) { _, _ ->
                prefs.spamDbUrl = SpamDbUpdater.DEFAULT_BASE_URL
                snack(getString(R.string.db_url_saved))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun populateSimSwitches() {
        val container = binding.pageSettings.simContainer
        container.removeAllViews()

        if (!hasPermission(Manifest.permission.READ_PHONE_STATE)) {
            val btn = MaterialButton(this).apply {
                text = getString(R.string.sim_grant_permission)
                backgroundTintList = ColorStateList.valueOf(colorOf(R.color.accent_teal_bg))
                setTextColor(colorOf(R.color.accent_teal))
                setOnClickListener {
                    permissionsLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE))
                }
            }
            container.addView(btn)
            return
        }

        val tm = getSystemService(TelecomManager::class.java)
        val accounts = try {
            tm.callCapablePhoneAccounts
        } catch (_: SecurityException) {
            emptyList()
        }

        if (accounts.isEmpty()) {
            container.addView(TextView(this).apply {
                text = getString(R.string.sim_none_detected)
                setTextColor(colorOf(R.color.text_secondary))
                textSize = 13f
            })
            return
        }

        accounts.forEachIndexed { index, handle ->
            val label = try {
                tm.getPhoneAccount(handle)?.label?.toString()
            } catch (_: SecurityException) {
                null
            }?.takeIf { it.isNotBlank() } ?: getString(R.string.sim_n, index + 1)

            val sw = MaterialSwitch(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
                text = getString(R.string.sim_block_on, label)
                setTextColor(colorOf(R.color.text_primary))
                thumbTintList = ContextCompat.getColorStateList(this@MainActivity, R.color.switch_thumb_selector)
                trackTintList = ContextCompat.getColorStateList(this@MainActivity, R.color.switch_track_selector)
                isChecked = prefs.simBlockEnabled(handle.id)
                setOnCheckedChangeListener { _, checked ->
                    prefs.setSimBlockEnabled(handle.id, checked)
                }
            }
            container.addView(sw)
        }
    }

    private fun exportBackupTo(uri: Uri) {
        try {
            val json = BackupManager.exportJson(this)
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            }
            snack(getString(R.string.backup_exported, blacklistStore.count(), whitelistStore.count()))
        } catch (e: Exception) {
            snack(getString(R.string.backup_failed, e.message ?: "error"))
        }
    }

    private fun importBackupFrom(uri: Uri) {
        try {
            val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("empty file")
            val summary = BackupManager.importJson(this, json)
            refreshAll()
            snack(getString(R.string.backup_imported, summary.blacklistCount, summary.whitelistCount))
        } catch (e: Exception) {
            snack(getString(R.string.backup_failed, e.message ?: "error"))
        }
    }

    // ------------------------------------------------------------ Onboarding

    private fun showOnboardingDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_onboarding, null)
        onboardingView = view

        view.findViewById<MaterialButton>(R.id.onboardRoleBtn).setOnClickListener {
            requestScreeningRole()
        }
        view.findViewById<MaterialButton>(R.id.onboardContactsBtn).setOnClickListener {
            permissionsLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
        }
        view.findViewById<MaterialButton>(R.id.onboardPhoneBtn).setOnClickListener {
            val perms = mutableListOf(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            permissionsLauncher.launch(perms.toTypedArray())
        }
        view.findViewById<MaterialButton>(R.id.onboardDoneBtn).setOnClickListener {
            prefs.onboardingDone = true
            onboardingDialog?.dismiss()
            onboardingDialog = null
            onboardingView = null
        }

        onboardingDialog = MaterialAlertDialogBuilder(this)
            .setView(view)
            .setCancelable(true)
            .setOnDismissListener {
                prefs.onboardingDone = true
                onboardingView = null
            }
            .show()

        updateOnboardingState()
    }

    private fun updateOnboardingState() {
        val v = onboardingView ?: return
        styleGrantBtn(v.findViewById(R.id.onboardRoleBtn), hasScreeningRole())
        styleGrantBtn(v.findViewById(R.id.onboardContactsBtn), hasPermission(Manifest.permission.READ_CONTACTS))
        val phoneOk = hasPermission(Manifest.permission.READ_PHONE_STATE) &&
            (Build.VERSION.SDK_INT < 33 || hasPermission(Manifest.permission.POST_NOTIFICATIONS))
        styleGrantBtn(v.findViewById(R.id.onboardPhoneBtn), phoneOk)
    }

    private fun styleGrantBtn(btn: MaterialButton, granted: Boolean) {
        btn.isEnabled = !granted
        btn.setText(if (granted) R.string.granted else R.string.grant)
        btn.backgroundTintList = ColorStateList.valueOf(
            colorOf(if (granted) R.color.accent_teal_bg else R.color.accent_orange_bg)
        )
        btn.setTextColor(colorOf(if (granted) R.color.accent_teal else R.color.accent_orange))
    }

    // --------------------------------------------------------------- Helpers

    private fun hasScreeningRole(): Boolean {
        val rm = getSystemService(RoleManager::class.java)
        return rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
    }

    private fun requestScreeningRole() {
        val rm = getSystemService(RoleManager::class.java)
        roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
    }

    private fun hasPermission(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun isInContacts(number: String): Boolean = try {
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number)
        )
        contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
            ?.use { it.count > 0 } ?: false
    } catch (_: SecurityException) {
        false
    }

    private fun currentMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    private fun formatMinutes(minutes: Int): String =
        String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60)

    private fun colorOf(resId: Int) = ContextCompat.getColor(this, resId)

    private fun snack(message: String) {
        Snackbar.make(binding.bottomNavWrapper, message, Snackbar.LENGTH_LONG)
            .setAnchorView(binding.bottomNavWrapper)
            .show()
    }

    private fun reasonLabel(reason: String): String = when (reason) {
        BlockedCallStore.REASON_BLACKLIST -> getString(R.string.reason_blacklist)
        BlockedCallStore.REASON_HIDDEN -> getString(R.string.reason_hidden)
        BlockedCallStore.REASON_SPAM -> getString(R.string.reason_spam)
        else -> getString(R.string.reason_not_in_contacts)
    }

    // -------------------------------------------------------------- Adapters

    private data class RuleRow(
        val id: Long,
        val pattern: String,
        val label: String,
        val isWhitelist: Boolean
    )

    private inner class RuleAdapter(
        private val onEdit: (RuleRow) -> Unit,
        private val onDelete: (RuleRow) -> Unit
    ) : RecyclerView.Adapter<RuleAdapter.Holder>() {

        private var items: List<RuleRow> = emptyList()

        fun submit(newItems: List<RuleRow>) {
            items = newItems
            notifyDataSetChanged()
        }

        inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
            val badge: View = view.findViewById(R.id.ruleIconBadge)
            val icon: ImageView = view.findViewById(R.id.ruleIcon)
            val pattern: TextView = view.findViewById(R.id.itemPattern)
            val label: TextView = view.findViewById(R.id.itemLabel)
            val editBtn: View = view.findViewById(R.id.itemEdit)
            val deleteBtn: View = view.findViewById(R.id.itemDelete)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_rule, parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val accent = colorOf(if (item.isWhitelist) R.color.accent_teal else R.color.accent_orange)
            holder.badge.setBackgroundResource(
                if (item.isWhitelist) R.drawable.bg_badge_teal else R.drawable.bg_badge_orange
            )
            holder.icon.setImageResource(if (item.isWhitelist) R.drawable.ic_whitelist else R.drawable.ic_block)
            ImageViewCompat.setImageTintList(holder.icon, ColorStateList.valueOf(accent))
            holder.pattern.text = item.pattern
            holder.label.text = item.label
            holder.label.visibility = if (item.label.isEmpty()) View.GONE else View.VISIBLE
            holder.editBtn.setOnClickListener { onEdit(item) }
            holder.deleteBtn.setOnClickListener { onDelete(item) }
        }

        override fun getItemCount() = items.size
    }

    private inner class BlockedCallAdapter(
        private val onClick: (BlockedCall) -> Unit
    ) : RecyclerView.Adapter<BlockedCallAdapter.Holder>() {

        private var items: List<BlockedCall> = emptyList()

        fun submit(newItems: List<BlockedCall>) {
            items = newItems
            notifyDataSetChanged()
        }

        inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
            val badge: View = view.findViewById(R.id.logIconBadge)
            val icon: ImageView = view.findViewById(R.id.logIcon)
            val number: TextView = view.findViewById(R.id.itemNumber)
            val detail: TextView = view.findViewById(R.id.itemDetail)
            val time: TextView = view.findViewById(R.id.itemTime)
            val reason: TextView = view.findViewById(R.id.itemReason)
            val action: TextView = view.findViewById(R.id.itemAction)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_blocked, parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.number.text = item.number
            holder.detail.text = item.detail
            holder.detail.visibility = if (item.detail.isBlank()) View.GONE else View.VISIBLE
            holder.time.text = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(item.timestamp))
            holder.reason.text = reasonLabel(item.reason)

            val isGold = item.reason == BlockedCallStore.REASON_HIDDEN
            val bgRes = if (isGold) R.drawable.bg_badge_gold else R.drawable.bg_badge_orange
            val fgColor = colorOf(if (isGold) R.color.accent_gold else R.color.accent_orange)
            holder.badge.setBackgroundResource(bgRes)
            holder.reason.setBackgroundResource(bgRes)
            holder.reason.setTextColor(fgColor)
            holder.icon.setImageResource(
                if (item.action == BlockAction.SILENCE.key) R.drawable.ic_silence
                else if (isGold) R.drawable.ic_warning
                else R.drawable.ic_block
            )
            ImageViewCompat.setImageTintList(holder.icon, ColorStateList.valueOf(fgColor))

            if (item.action == BlockAction.SILENCE.key) {
                holder.action.visibility = View.VISIBLE
                holder.action.setText(R.string.action_silenced)
            } else {
                holder.action.visibility = View.GONE
            }

            holder.itemView.setOnClickListener { onClick(item) }
        }

        override fun getItemCount() = items.size
    }

    companion object {
        private const val SUBTAB_BLACKLIST = 0
        private const val SUBTAB_WHITELIST = 1
        private const val SUBTAB_SIMULATOR = 2
        private const val FILTER_ALL = "all"
        private const val STATE_NAV_ID = "state_nav_id"
        private const val STATE_LIST_SUBTAB = "state_list_subtab"
    }
}
