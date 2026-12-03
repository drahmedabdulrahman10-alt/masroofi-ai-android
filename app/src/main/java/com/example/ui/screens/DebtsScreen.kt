package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DebtEntryEntity
import com.example.data.local.DebtKind
import com.example.data.local.DefaultWallets
import com.example.data.local.PersonEntity
import com.example.data.preferences.SupportedCurrencies
import com.example.domain.FinancialCalculator
import com.example.domain.MoneyUtils
import com.example.domain.PersonDebtBalance
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.IsoDateSelectorField
import com.example.ui.theme.MasroofiFinanceTheme
import com.example.ui.theme.MasroofiIcons
import com.example.ui.viewmodel.MasroofiUiState
import java.util.Locale
import kotlin.math.abs

private enum class DebtListFilter(val arabicLabel: String) {
    ALL("الكل"),
    OWED_TO_ME("ليا"),
    I_OWE("عليا"),
    SETTLED("مسددين")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtsScreen(
    uiState: MasroofiUiState,
    initialOpenAddPerson: Boolean = false,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onClose: () -> Unit,
    onToggleHideBalances: () -> Unit = {},
    onSavePerson: (
        existingId: String?,
        name: String,
        phone: String,
        notes: String,
        isArchived: Boolean,
        onSuccess: (PersonEntity) -> Unit
    ) -> Unit,
    onArchivePerson: (personId: String, archived: Boolean) -> Unit,
    onDeletePerson: (personId: String) -> Unit,
    onAddDebtEntry: (
        personId: String,
        kind: DebtKind,
        amountText: String,
        isoDate: String,
        walletId: String,
        note: String,
        affectsBalance: Boolean,
        dueIsoDate: String?,
        currencyCode: String?,
        onSuccess: (DebtEntryEntity) -> Unit
    ) -> Unit,
    onUpdateDebtEntry: (
        entryId: String,
        kind: DebtKind,
        amountText: String,
        isoDate: String,
        walletId: String,
        note: String,
        affectsBalance: Boolean,
        dueIsoDate: String?,
        currencyCode: String?,
        onSuccess: (DebtEntryEntity) -> Unit
    ) -> Unit,
    onDeleteDebtEntry: (entryId: String) -> Unit,
    onSettlePerson: (
        personId: String,
        walletId: String,
        affectsBalance: Boolean,
        currencyCode: String?,
        onSuccess: (DebtEntryEntity) -> Unit
    ) -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val currencyCode = uiState.preferences.currencyCode
    val currencySymbol = uiState.preferences.currencySymbol
    val hideBalances = uiState.preferences.hideBalances

    var selectedPersonId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(DebtListFilter.ALL) }
    var showArchived by rememberSaveable { mutableStateOf(false) }

    var showPersonDialog by rememberSaveable { mutableStateOf(initialOpenAddPerson) }
    var editingPersonId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeletePersonId by rememberSaveable { mutableStateOf<String?>(null) }

    var showEntryDialog by rememberSaveable { mutableStateOf(false) }
    var entryDialogKind by rememberSaveable { mutableStateOf(DebtKind.LENT) }
    var editingEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteEntryId by rememberSaveable { mutableStateOf<String?>(null) }

    var showSettleDialog by rememberSaveable { mutableStateOf(false) }
    var showDetailMenu by remember { mutableStateOf(false) }

    val selectedPersonBalance = remember(uiState.debtSummary.personBalances, selectedPersonId) {
        selectedPersonId?.let { id ->
            uiState.debtSummary.personBalances.firstOrNull { it.person.id == id }
        }
    }

    LaunchedEffect(selectedPersonId, uiState.people) {
        if (selectedPersonId != null && uiState.people.none { it.id == selectedPersonId }) {
            selectedPersonId = null
        }
    }

    BackHandler {
        if (selectedPersonId != null) {
            selectedPersonId = null
        } else {
            onClose()
        }
    }

    val editingPerson = remember(uiState.people, editingPersonId) {
        editingPersonId?.let { id -> uiState.people.firstOrNull { it.id == id } }
    }
    val personPendingDelete = remember(uiState.people, pendingDeletePersonId) {
        pendingDeletePersonId?.let { id -> uiState.people.firstOrNull { it.id == id } }
    }
    val editingEntry = remember(uiState.debtEntries, editingEntryId) {
        editingEntryId?.let { id -> uiState.debtEntries.firstOrNull { it.id == id } }
    }
    val entryPendingDelete = remember(uiState.debtEntries, pendingDeleteEntryId) {
        pendingDeleteEntryId?.let { id -> uiState.debtEntries.firstOrNull { it.id == id } }
    }

    val selectedPersonEntries = remember(uiState.debtEntries, selectedPersonId) {
        if (selectedPersonId == null) {
            emptyList()
        } else {
            uiState.debtEntries
                .filter { it.personId == selectedPersonId }
                .sortedWith(
                    compareByDescending<DebtEntryEntity> { it.entryDate }
                        .thenByDescending { it.createdAt }
                        .thenByDescending { it.id }
                )
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (selectedPersonBalance == null) {
                TopAppBar(
                    title = {
                        Text(
                            text = "ليا وعليا",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("debts_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع"
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onToggleHideBalances,
                            modifier = Modifier.testTag("debts_toggle_hide_btn")
                        ) {
                            Icon(
                                imageVector = if (hideBalances) MasroofiIcons.Visibility else MasroofiIcons.VisibilityOff,
                                contentDescription = if (hideBalances) "إظهار الأرصدة" else "إخفاء الأرصدة"
                            )
                        }
                    }
                )
            } else {
                val person = selectedPersonBalance.person
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = person.name,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (person.phone.isNotBlank()) {
                                Text(
                                    text = person.phone,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { selectedPersonId = null },
                            modifier = Modifier.testTag("person_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "العودة لقائمة الأشخاص"
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val statement = buildArabicShareStatement(
                                    balance = selectedPersonBalance,
                                    entries = selectedPersonEntries,
                                    currencySymbol = currencySymbol
                                )
                                runCatching {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "ملخص حساب - ${person.name}")
                                        putExtra(Intent.EXTRA_TEXT, statement)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(sendIntent, "مشاركة ملخص الحساب")
                                    )
                                }.onFailure {
                                    onShowMessage("لا يوجد تطبيق مناسب للمشاركة")
                                }
                            },
                            modifier = Modifier.testTag("person_detail_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "مشاركة"
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showDetailMenu = true },
                                modifier = Modifier.testTag("person_detail_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "خيارات الشخص"
                                )
                            }
                            DropdownMenu(
                                expanded = showDetailMenu,
                                onDismissRequest = { showDetailMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("تعديل بيانات الشخص") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Edit, contentDescription = null)
                                    },
                                    onClick = {
                                        showDetailMenu = false
                                        editingPersonId = person.id
                                        showPersonDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(if (person.isArchived) "إلغاء الأرشفة" else "أرشفة الحساب")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (person.isArchived) MasroofiIcons.Unarchive else MasroofiIcons.Archive,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showDetailMenu = false
                                        onArchivePerson(person.id, !person.isArchived)
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "حذف الشخص",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = MasroofiIcons.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showDetailMenu = false
                                        pendingDeletePersonId = person.id
                                    }
                                )
                            }
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (selectedPersonBalance == null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        editingPersonId = null
                        showPersonDialog = true
                    },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("إضافة شخص") },
                    modifier = Modifier.testTag("debts_add_person_fab")
                )
            }
        }
    ) { innerPadding ->
        if (selectedPersonBalance == null) {
            DebtsListContent(
                uiState = uiState,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                selectedFilter = selectedFilter,
                onSelectFilter = { selectedFilter = it },
                showArchived = showArchived,
                onToggleShowArchived = { showArchived = !showArchived },
                onSelectPerson = { selectedPersonId = it },
                onAddFirstPerson = {
                    editingPersonId = null
                    showPersonDialog = true
                },
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            PersonDetailContent(
                balance = selectedPersonBalance,
                entries = selectedPersonEntries,
                currencySymbol = currencySymbol,
                hideBalances = hideBalances,
                onQuickAction = { kind ->
                    editingEntryId = null
                    entryDialogKind = kind
                    showEntryDialog = true
                },
                onOpenSettle = { showSettleDialog = true },
                onEditPerson = {
                    editingPersonId = selectedPersonBalance.person.id
                    showPersonDialog = true
                },
                onToggleArchive = {
                    onArchivePerson(selectedPersonBalance.person.id, !selectedPersonBalance.person.isArchived)
                },
                onDeletePerson = {
                    pendingDeletePersonId = selectedPersonBalance.person.id
                },
                onEditEntry = { entry ->
                    editingEntryId = entry.id
                    entryDialogKind = entry.kind
                    showEntryDialog = true
                },
                onDeleteEntry = { entry ->
                    pendingDeleteEntryId = entry.id
                },
                modifier = Modifier.padding(innerPadding)
            )
        }
    }

    if (showPersonDialog) {
        PersonFormDialog(
            existingPerson = editingPerson,
            onDismiss = {
                showPersonDialog = false
                editingPersonId = null
            },
            onSave = { existingId, name, phone, notes, isArchived ->
                onSavePerson(existingId, name, phone, notes, isArchived) { savedPerson ->
                    showPersonDialog = false
                    editingPersonId = null
                    if (existingId == null && selectedPersonId == null) {
                        selectedPersonId = savedPerson.id
                    }
                }
            }
        )
    }

    if (showEntryDialog && selectedPersonBalance != null) {
        DebtEntryFormDialog(
            personName = selectedPersonBalance.person.name,
            initialKind = entryDialogKind,
            existingEntry = editingEntry,
            activeCurrencySymbol = currencySymbol,
            onDismiss = {
                showEntryDialog = false
                editingEntryId = null
            },
            onSave = { kind, amountText, isoDate, walletId, note, affectsBalance, dueIsoDate ->
                if (editingEntry != null) {
                    onUpdateDebtEntry(
                        editingEntry.id,
                        kind,
                        amountText,
                        isoDate,
                        walletId,
                        note,
                        affectsBalance,
                        dueIsoDate,
                        editingEntry.currencyCode
                    ) {
                        showEntryDialog = false
                        editingEntryId = null
                    }
                } else {
                    onAddDebtEntry(
                        selectedPersonBalance.person.id,
                        kind,
                        amountText,
                        isoDate,
                        walletId,
                        note,
                        affectsBalance,
                        dueIsoDate,
                        currencyCode
                    ) {
                        showEntryDialog = false
                    }
                }
            }
        )
    }

    if (showSettleDialog && selectedPersonBalance != null && selectedPersonBalance.netMinorUnits != 0L) {
        SettlePersonDialog(
            balance = selectedPersonBalance,
            currencySymbol = currencySymbol,
            onDismiss = { showSettleDialog = false },
            onConfirmSettle = { walletId, affectsBalance ->
                onSettlePerson(
                    selectedPersonBalance.person.id,
                    walletId,
                    affectsBalance,
                    currencyCode
                ) {
                    showSettleDialog = false
                }
            }
        )
    }

    if (personPendingDelete != null) {
        ConfirmDeleteDialog(
            title = "حذف الشخص",
            message = "هل أنت متأكد من حذف (${personPendingDelete.name})؟ سيتم حذف جميع حركات المديونية المرتبطة به نهائياً ولا يمكن التراجع.",
            onConfirm = {
                onDeletePerson(personPendingDelete.id)
                if (selectedPersonId == personPendingDelete.id) {
                    selectedPersonId = null
                }
                pendingDeletePersonId = null
            },
            onDismiss = { pendingDeletePersonId = null }
        )
    }

    if (entryPendingDelete != null) {
        val entryCurrency = SupportedCurrencies.fromCode(entryPendingDelete.currencyCode).symbol
        ConfirmDeleteDialog(
            title = "حذف حركة المديونية",
            message = "هل أنت متأكد من حذف حركة (${entryPendingDelete.kind.arabicLabel}) بمبلغ ${MoneyUtils.formatMinorUnits(entryPendingDelete.amountMinorUnits, entryCurrency)}؟",
            onConfirm = {
                onDeleteDebtEntry(entryPendingDelete.id)
                pendingDeleteEntryId = null
            },
            onDismiss = { pendingDeleteEntryId = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebtsListContent(
    uiState: MasroofiUiState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedFilter: DebtListFilter,
    onSelectFilter: (DebtListFilter) -> Unit,
    showArchived: Boolean,
    onToggleShowArchived: () -> Unit,
    onSelectPerson: (String) -> Unit,
    onAddFirstPerson: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = MasroofiFinanceTheme.colors
    val debtSummary = uiState.debtSummary
    val currency = uiState.preferences.currencySymbol
    val hideBalances = uiState.preferences.hideBalances

    val archivedCount = remember(uiState.people) {
        uiState.people.count { it.isArchived }
    }

    val filteredBalances = remember(
        debtSummary.personBalances,
        searchQuery,
        selectedFilter,
        showArchived
    ) {
        val query = searchQuery.trim().lowercase(Locale.ROOT)
        debtSummary.personBalances
            .filter { bal ->
                val matchesArchive = showArchived || !bal.person.isArchived
                val matchesQuery = query.isEmpty() ||
                    bal.person.name.lowercase(Locale.ROOT).contains(query) ||
                    bal.person.phone.lowercase(Locale.ROOT).contains(query) ||
                    bal.person.notes.lowercase(Locale.ROOT).contains(query)
                val matchesFilter = when (selectedFilter) {
                    DebtListFilter.ALL -> true
                    DebtListFilter.OWED_TO_ME -> bal.netMinorUnits > 0L
                    DebtListFilter.I_OWE -> bal.netMinorUnits < 0L
                    DebtListFilter.SETTLED -> bal.netMinorUnits == 0L
                }
                matchesArchive && matchesQuery && matchesFilter
            }
            .sortedWith(
                compareBy<PersonDebtBalance> { it.person.isArchived }
                    .thenByDescending { it.netMinorUnits != 0L }
                    .thenByDescending { abs(it.netMinorUnits) }
                    .thenBy { it.person.name }
            )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("debts_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary Header
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DebtStatBox(
                            title = "ليا عند الناس",
                            amount = MoneyUtils.formatMinorUnits(
                                debtSummary.totalOwedToMeMinorUnits,
                                currency,
                                masked = hideBalances
                            ),
                            valueColor = financeColors.income,
                            containerColor = financeColors.incomeContainer.copy(alpha = 0.6f),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        DebtStatBox(
                            title = "عليا للناس",
                            amount = MoneyUtils.formatMinorUnits(
                                debtSummary.totalIOweMinorUnits,
                                currency,
                                masked = hideBalances
                            ),
                            valueColor = financeColors.danger,
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        val netColor = if (debtSummary.netOverallMinorUnits >= 0L) {
                            financeColors.income
                        } else {
                            financeColors.danger
                        }
                        DebtStatBox(
                            title = "الصافي",
                            amount = MoneyUtils.formatMinorUnits(
                                debtSummary.netOverallMinorUnits,
                                currency,
                                showPlusSign = true,
                                masked = hideBalances
                            ),
                            valueColor = netColor,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }

                    if (debtSummary.foreignCurrencyEntryCount > 0) {
                        Text(
                            text = "يوجد ${debtSummary.foreignCurrencyEntryCount} حركات مسجلة بعملات أخرى غير (${uiState.preferences.currencyCode}).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Search & Filter Controls
        if (uiState.people.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("ابحث بالاسم أو الهاتف أو الملاحظات...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = "مسح البحث")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("debts_search_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DebtListFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { onSelectFilter(filter) },
                                label = { Text(filter.arabicLabel) },
                                modifier = Modifier.testTag("debts_filter_${filter.name}")
                            )
                        }
                        if (archivedCount > 0 || showArchived) {
                            FilterChip(
                                selected = showArchived,
                                onClick = onToggleShowArchived,
                                label = { Text("المؤرشفين ($archivedCount)") },
                                modifier = Modifier.testTag("debts_show_archived_chip")
                            )
                        }
                    }
                }
            }
        }

        // People List or Empty State
        if (uiState.people.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "لسه مفيش أشخاص مسجلين",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "أضف أول شخص لتسجيل السلف والديون ومتابعة اللي ليك واللي عليك أولاً بأول.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onAddFirstPerson,
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("أضف أول شخص")
                        }
                    }
                }
            }
        } else if (filteredBalances.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "مفيش حسابات مطابقة للبحث أو الفلتر الحالي",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = filteredBalances,
                key = { it.person.id }
            ) { balance ->
                PersonBalanceCard(
                    balance = balance,
                    currencySymbol = currency,
                    hideBalances = hideBalances,
                    onClick = { onSelectPerson(balance.person.id) }
                )
            }
        }
    }
}

@Composable
private fun DebtStatBox(
    title: String,
    amount: String,
    valueColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = amount,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PersonBalanceCard(
    balance: PersonDebtBalance,
    currencySymbol: String,
    hideBalances: Boolean,
    onClick: () -> Unit
) {
    val financeColors = MasroofiFinanceTheme.colors
    val person = balance.person
    val net = balance.netMinorUnits
    val statusLabel: String
    val statusColor: Color
    val badgeBg: Color
    when {
        net > 0L -> {
            statusLabel = "ليك عنده"
            statusColor = financeColors.income
            badgeBg = financeColors.incomeContainer
        }
        net < 0L -> {
            statusLabel = "عليك له"
            statusColor = financeColors.danger
            badgeBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        }
        else -> {
            statusLabel = "خالصين"
            statusColor = MaterialTheme.colorScheme.onSurfaceVariant
            badgeBg = MaterialTheme.colorScheme.surfaceVariant
        }
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("debts_person_card_${person.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                val initial = person.name.trim().firstOrNull()?.toString() ?: "؟"
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = statusColor
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (person.isArchived) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "مؤرشف",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                val metaParts = buildList {
                    add("${balance.entryCount} حركة")
                    if (person.phone.isNotBlank()) add(person.phone)
                    if (balance.nearestDueDateMillis != null) {
                        add("استحقاق ${MoneyUtils.formatShortArabicDate(balance.nearestDueDateMillis)}")
                    }
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (net == 0L && !hideBalances) {
                        "0 $currencySymbol"
                    } else {
                        MoneyUtils.formatMinorUnits(
                            minorUnits = abs(net),
                            currencySymbol = currencySymbol,
                            masked = hideBalances
                        )
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PersonDetailContent(
    balance: PersonDebtBalance,
    entries: List<DebtEntryEntity>,
    currencySymbol: String,
    hideBalances: Boolean,
    onQuickAction: (DebtKind) -> Unit,
    onOpenSettle: () -> Unit,
    onEditPerson: () -> Unit,
    onToggleArchive: () -> Unit,
    onDeletePerson: () -> Unit,
    onEditEntry: (DebtEntryEntity) -> Unit,
    onDeleteEntry: (DebtEntryEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = MasroofiFinanceTheme.colors
    val person = balance.person
    val net = balance.netMinorUnits
    val netColor = when {
        net > 0L -> financeColors.income
        net < 0L -> financeColors.danger
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusHeadline = when {
        net > 0L -> "ليك عند ${person.name}"
        net < 0L -> "عليك لـ ${person.name}"
        else -> "خالصين — الحساب متوازن"
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("person_detail_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Net Summary Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = statusHeadline,
                                style = MaterialTheme.typography.titleSmall,
                                color = netColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = MoneyUtils.formatMinorUnits(
                                    minorUnits = abs(net),
                                    currencySymbol = currencySymbol,
                                    masked = hideBalances
                                ),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = netColor
                            )
                        }
                        if (person.isArchived) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "مؤرشف",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (person.phone.isNotBlank() || person.notes.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (person.phone.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Phone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = person.phone,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (person.notes.isNotBlank()) {
                                Text(
                                    text = person.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "سلّفته: ${MoneyUtils.formatMinorUnits(balance.lentMinorUnits, currencySymbol, masked = hideBalances)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "رجّعلي: ${MoneyUtils.formatMinorUnits(balance.repaidToMeMinorUnits, currencySymbol, masked = hideBalances)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "استلفت منه: ${MoneyUtils.formatMinorUnits(balance.borrowedMinorUnits, currencySymbol, masked = hideBalances)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "سدّدت له: ${MoneyUtils.formatMinorUnits(balance.iRepaidMinorUnits, currencySymbol, masked = hideBalances)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Quick Actions Grid + Settle + Person Management Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickDebtActionButton(
                        label = "سلّفته",
                        containerColor = financeColors.incomeContainer,
                        contentColor = financeColors.income,
                        onClick = { onQuickAction(DebtKind.LENT) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("person_action_LENT")
                    )
                    QuickDebtActionButton(
                        label = "رجّعلي",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { onQuickAction(DebtKind.REPAID_TO_ME) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("person_action_REPAID_TO_ME")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickDebtActionButton(
                        label = "استلفت منه",
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        contentColor = financeColors.danger,
                        onClick = { onQuickAction(DebtKind.BORROWED) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("person_action_BORROWED")
                    )
                    QuickDebtActionButton(
                        label = "رجّعتله",
                        containerColor = financeColors.warningContainer,
                        contentColor = financeColors.warning,
                        onClick = { onQuickAction(DebtKind.I_REPAID) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("person_action_I_REPAID")
                    )
                }

                if (net != 0L) {
                    Button(
                        onClick = onOpenSettle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                            .testTag("person_action_settle"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = "تسوية الحساب (${MoneyUtils.formatMinorUnits(abs(net), currencySymbol, masked = hideBalances)})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onEditPerson,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 42.dp)
                    ) {
                        Text("تعديل", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onToggleArchive,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 42.dp)
                    ) {
                        Text(if (person.isArchived) "استعادة" else "أرشفة", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onDeletePerson,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 42.dp)
                    ) {
                        Text("حذف", maxLines = 1)
                    }
                }
            }
        }

        // 3. History Header & Entries
        item {
            Text(
                text = "سجل الحركات (${entries.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (entries.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "لا توجد حركات مسجلة مع ${person.name} بعد",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "استخدم الأزرار بالأعلى لتسجيل سلفة أو سداد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = entries,
                key = { it.id }
            ) { entry ->
                DebtEntryItemCard(
                    entry = entry,
                    hideBalances = hideBalances,
                    onEdit = { onEditEntry(entry) },
                    onDelete = { onDeleteEntry(entry) }
                )
            }
        }
    }
}

@Composable
private fun QuickDebtActionButton(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DebtEntryItemCard(
    entry: DebtEntryEntity,
    hideBalances: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val financeColors = MasroofiFinanceTheme.colors
    var showMenu by remember { mutableStateOf(false) }

    val currencySymbol = remember(entry.currencyCode) {
        SupportedCurrencies.fromCode(entry.currencyCode).symbol
    }
    val walletLabel = remember(entry.walletId) {
        DefaultWallets.fromId(entry.walletId).arabicName
    }
    val cashDelta = remember(entry) { FinancialCalculator.debtEntryCashDelta(entry) }

    val kindColor = when (entry.kind) {
        DebtKind.LENT -> financeColors.income
        DebtKind.REPAID_TO_ME -> MaterialTheme.colorScheme.primary
        DebtKind.BORROWED -> financeColors.danger
        DebtKind.I_REPAID -> financeColors.warning
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onEdit,
                onLongClick = { showMenu = true }
            )
            .testTag("debt_entry_card_${entry.id}")
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = kindColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = entry.kind.arabicLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = kindColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        if (!entry.affectsBalance) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "بدون أثر على الرصيد",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val meta = buildList {
                        add(MoneyUtils.formatShortArabicDate(entry.entryDate))
                        add(walletLabel)
                        if (entry.dueDate != null) {
                            add("استحقاق: ${MoneyUtils.formatShortArabicDate(entry.dueDate)}")
                        }
                    }.joinToString(" • ")

                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (entry.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = entry.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = MoneyUtils.formatMinorUnits(
                            minorUnits = entry.amountMinorUnits,
                            currencySymbol = currencySymbol,
                            masked = hideBalances
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = kindColor,
                        maxLines = 1
                    )
                    if (entry.affectsBalance && cashDelta != 0L) {
                        Text(
                            text = "المحفظة: ${MoneyUtils.formatMinorUnits(cashDelta, currencySymbol, showPlusSign = true, masked = hideBalances)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (cashDelta > 0) financeColors.income else financeColors.expense,
                            maxLines = 1
                        )
                    }
                    Row {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("edit_debt_entry_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "تعديل الحركة",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("delete_debt_entry_${entry.id}")
                        ) {
                            Icon(
                                imageVector = MasroofiIcons.DeleteOutline,
                                contentDescription = "حذف الحركة",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("تعديل") },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = {
                        showMenu = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = { Text("حذف", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            MasroofiIcons.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        showMenu = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun PersonFormDialog(
    existingPerson: PersonEntity?,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        phone: String,
        notes: String,
        isArchived: Boolean
    ) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(existingPerson?.name ?: "") }
    var phone by rememberSaveable { mutableStateOf(existingPerson?.phone ?: "") }
    var notes by rememberSaveable { mutableStateOf(existingPerson?.notes ?: "") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 20.dp),
        title = {
            Text(
                text = if (existingPerson != null) "تعديل بيانات الشخص" else "إضافة شخص جديد",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMessage = null
                    },
                    label = { Text("الاسم (مطلوب)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("person_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("رقم الموبايل (اختياري)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("person_phone_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (اختياري)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("person_notes_input")
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        errorMessage = "يرجى إدخال اسم الشخص"
                    } else {
                        onSave(
                            existingPerson?.id,
                            cleanName,
                            phone.trim(),
                            notes.trim(),
                            existingPerson?.isArchived ?: false
                        )
                    }
                },
                modifier = Modifier.testTag("person_save_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebtEntryFormDialog(
    personName: String,
    initialKind: DebtKind,
    existingEntry: DebtEntryEntity?,
    activeCurrencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (
        kind: DebtKind,
        amountText: String,
        isoDate: String,
        walletId: String,
        note: String,
        affectsBalance: Boolean,
        dueIsoDate: String?
    ) -> Unit
) {
    val displayCurrencySymbol = remember(existingEntry, activeCurrencySymbol) {
        if (existingEntry != null) {
            SupportedCurrencies.fromCode(existingEntry.currencyCode).symbol
        } else {
            activeCurrencySymbol
        }
    }

    var selectedKind by rememberSaveable {
        mutableStateOf(existingEntry?.kind ?: initialKind)
    }
    var amountText by rememberSaveable {
        mutableStateOf(
            existingEntry?.let { MoneyUtils.formatPlainMajorAmount(it.amountMinorUnits) } ?: ""
        )
    }
    var isoDate by rememberSaveable {
        mutableStateOf(
            existingEntry?.let { MoneyUtils.epochMillisToIsoDate(it.entryDate) }
                ?: MoneyUtils.todayIsoDate()
        )
    }
    var walletId by rememberSaveable {
        mutableStateOf(existingEntry?.walletId ?: DefaultWallets.CASH)
    }
    var note by rememberSaveable {
        mutableStateOf(existingEntry?.note ?: "")
    }
    var affectsBalance by rememberSaveable {
        mutableStateOf(existingEntry?.affectsBalance ?: true)
    }
    var hasDueDate by rememberSaveable {
        mutableStateOf(existingEntry?.dueDate != null)
    }
    var dueIsoDate by rememberSaveable {
        mutableStateOf(
            existingEntry?.dueDate?.let { MoneyUtils.epochMillisToIsoDate(it) }
                ?: MoneyUtils.shiftIsoDate(MoneyUtils.todayIsoDate(), 7)
        )
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 20.dp),
        title = {
            Text(
                text = if (existingEntry != null) {
                    "تعديل حركة • $personName"
                } else {
                    "${selectedKind.arabicLabel} • $personName"
                },
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DebtKind.entries.forEach { kind ->
                        FilterChip(
                            selected = selectedKind == kind,
                            onClick = { selectedKind = kind },
                            label = { Text(kind.arabicLabel) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorMessage = null
                    },
                    label = { Text("المبلغ ($displayCurrencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_entry_amount_input")
                )

                IsoDateSelectorField(
                    isoDate = isoDate,
                    onIsoDateChange = {
                        isoDate = it
                        errorMessage = null
                    },
                    showQuickChips = true,
                    textFieldTestTag = "debt_entry_date_input"
                )

                Text(
                    text = "المحفظة:",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DefaultWallets.all.forEach { w ->
                        FilterChip(
                            selected = walletId == w.id,
                            onClick = { walletId = w.id },
                            label = { Text(w.arabicName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("ملاحظات اختيارية") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("debt_entry_note_input")
                )

                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { affectsBalance = !affectsBalance }
                ) {
                    Checkbox(
                        checked = affectsBalance,
                        onCheckedChange = { affectsBalance = it },
                        modifier = Modifier.testTag("debt_entry_affects_balance_checkbox")
                    )
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Text(
                            text = "يأثر على رصيد المحفظة",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "اقفلها لو الفلوس ما طلعتش من محفظتك (مثلاً دين قديم)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { hasDueDate = !hasDueDate }
                ) {
                    Checkbox(
                        checked = hasDueDate,
                        onCheckedChange = { hasDueDate = it }
                    )
                    Text(
                        text = "تحديد تاريخ استحقاق (اختياري)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (hasDueDate) {
                    IsoDateSelectorField(
                        isoDate = dueIsoDate,
                        onIsoDateChange = {
                            dueIsoDate = it
                            errorMessage = null
                        },
                        label = "تاريخ الاستحقاق (YYYY-MM-DD)",
                        textFieldTestTag = "debt_entry_due_date_input"
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val minor = MoneyUtils.parseAmountToMinorUnits(amountText)
                    val dateEpoch = MoneyUtils.isoDateToEpochMillis(isoDate)
                    val dueEpoch = if (hasDueDate) MoneyUtils.isoDateToEpochMillis(dueIsoDate) else 0L
                    when {
                        minor == null || minor <= 0L ->
                            errorMessage = "يرجى إدخال مبلغ صحيح أكبر من الصفر"
                        dateEpoch == null ->
                            errorMessage = "يرجى إدخال تاريخ صحيح بالصيغة YYYY-MM-DD"
                        hasDueDate && dueEpoch == null ->
                            errorMessage = "يرجى إدخال تاريخ استحقاق صحيح بالصيغة YYYY-MM-DD"
                        else -> onSave(
                            selectedKind,
                            amountText,
                            isoDate,
                            walletId,
                            note,
                            affectsBalance,
                            if (hasDueDate) dueIsoDate else null
                        )
                    }
                },
                modifier = Modifier.testTag("debt_entry_save_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettlePersonDialog(
    balance: PersonDebtBalance,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirmSettle: (walletId: String, affectsBalance: Boolean) -> Unit
) {
    var walletId by rememberSaveable { mutableStateOf(DefaultWallets.CASH) }
    var affectsBalance by rememberSaveable { mutableStateOf(true) }

    val net = balance.netMinorUnits
    val formattedAmount = MoneyUtils.formatMinorUnits(abs(net), currencySymbol, masked = false)
    val summaryMessage = if (net > 0L) {
        "سيتم تسجيل تحصيل مبلغ $formattedAmount من (${balance.person.name}) لتصفير الحساب."
    } else {
        "سيتم تسجيل سداد مبلغ $formattedAmount إلى (${balance.person.name}) لتصفير الحساب."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 20.dp),
        title = { Text("تسوية الحساب", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = summaryMessage,
                    style = MaterialTheme.typography.bodyMedium
                )

                Text(
                    text = "المحفظة:",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DefaultWallets.all.forEach { w ->
                        FilterChip(
                            selected = walletId == w.id,
                            onClick = { walletId = w.id },
                            label = { Text(w.arabicName) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { affectsBalance = !affectsBalance }
                ) {
                    Checkbox(
                        checked = affectsBalance,
                        onCheckedChange = { affectsBalance = it }
                    )
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Text(
                            text = "يأثر على رصيد المحفظة",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "اقفلها لو التسوية تمت بدون حركة فعلية في المحفظة",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmSettle(walletId, affectsBalance) },
                modifier = Modifier.testTag("confirm_settle_button")
            ) {
                Text("تأكيد التسوية")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

private fun buildArabicShareStatement(
    balance: PersonDebtBalance,
    entries: List<DebtEntryEntity>,
    currencySymbol: String
): String {
    val person = balance.person
    val net = balance.netMinorUnits
    val statusLine = when {
        net > 0L -> "الصافي: ليك عنده ${MoneyUtils.formatMinorUnits(net, currencySymbol, masked = false)}"
        net < 0L -> "الصافي: عليك له ${MoneyUtils.formatMinorUnits(-net, currencySymbol, masked = false)}"
        else -> "الصافي: خالصين (0 $currencySymbol)"
    }
    val sb = StringBuilder()
    sb.appendLine("ملخص حساب: ${person.name}")
    sb.appendLine(statusLine)
    if (entries.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("آخر الحركات:")
        entries.take(10).forEach { entry ->
            val sym = SupportedCurrencies.fromCode(entry.currencyCode).symbol
            val dateStr = MoneyUtils.epochMillisToIsoDate(entry.entryDate)
            val amtStr = MoneyUtils.formatMinorUnits(entry.amountMinorUnits, sym, masked = false)
            val notePart = if (entry.note.isNotBlank()) " - ${entry.note}" else ""
            sb.appendLine("• $dateStr | ${entry.kind.arabicLabel}: $amtStr$notePart")
        }
    }
    return sb.toString().trim()
}
