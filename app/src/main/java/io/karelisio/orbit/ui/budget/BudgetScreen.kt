@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.budget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.logic.ExpenseBalance
import io.karelisio.orbit.logic.formatEuros
import io.karelisio.orbit.ui.components.CascadeItem
import io.karelisio.orbit.ui.components.CollectMessages
import io.karelisio.orbit.ui.components.Dot
import io.karelisio.orbit.ui.components.EmptyState
import io.karelisio.orbit.ui.components.animateItemExpressive
import io.karelisio.orbit.ui.components.ScreenHeader
import io.karelisio.orbit.ui.components.ShapeBadge
import io.karelisio.orbit.ui.components.groupedItemShape
import io.karelisio.orbit.ui.components.rememberCascade
import io.karelisio.orbit.ui.components.screenInsets
import io.karelisio.orbit.ui.navigation.LocalBottomBarSpace
import io.karelisio.orbit.ui.orbitViewModel
import io.karelisio.orbit.ui.theme.rememberPersonColors

/** Budget partagé : total, qui doit combien à qui, dépenses ; ExpenseSheet pour créer / modifier. */
@Composable
fun BudgetScreen() {
    val viewModel = orbitViewModel { BudgetViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheet by viewModel.sheet.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectMessages(viewModel.messages, snackbarHostState)
    val bottomSpace = LocalBottomBarSpace.current
    val cascade = rememberCascade(contentShown = state.loaded)

    Scaffold(
        contentWindowInsets = screenInsets(),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = bottomSpace)) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::openNew,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Nouvelle dépense") },
                modifier = Modifier.padding(bottom = bottomSpace - 16.dp)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomSpace + 80.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "header") { ScreenHeader("Budget", modifier = Modifier.padding(bottom = 8.dp)) }
            if (!state.loaded) return@LazyColumn
            state.balance?.let { balance ->
                item(key = "balance") { BalanceCard(balance, Modifier.padding(bottom = 16.dp)) }
            }
            if (state.expenses.isEmpty()) {
                item(key = "empty") { EmptyState("Aucune dépense enregistrée.", Modifier.animateItemExpressive(this)) }
            }
            itemsIndexed(state.expenses, key = { _, item -> item.expense.id }) { index, item ->
                CascadeItem(index, cascade, Modifier.animateItemExpressive(this)) {
                    ExpenseCard(item, groupedItemShape(index, state.expenses.size)) { viewModel.openEdit(item.expense) }
                }
            }
        }
    }

    sheet?.let { current ->
        ExpenseSheet(
            state = current,
            memberId = state.memberId,
            partnerId = state.partnerId,
            onChange = viewModel::updateForm,
            onSave = viewModel::save,
            onAskDelete = viewModel::askDelete,
            onDelete = viewModel::delete,
            onDismiss = viewModel::closeSheet
        )
    }
}

@Composable
private fun BalanceCard(balance: ExpenseBalance, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ShapeBadge(MaterialShapes.Cookie7Sided, scheme.primary, size = 56.dp) {
                Icon(Icons.Rounded.Savings, contentDescription = null, tint = scheme.onPrimary)
            }
            Column(Modifier.weight(1f)) {
                Text("Total dépensé", style = MaterialTheme.typography.labelLarge)
                Text(formatEuros(balance.total), style = MaterialTheme.typography.headlineMediumEmphasized)
                Text(balanceSentence(balance), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ExpenseCard(item: ExpenseUi, shape: Shape, onOpen: () -> Unit) {
    val payer = rememberPersonColors(item.payerColorHex)
    Card(
        onClick = onOpen,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Dot(payer.accent, size = 12.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    item.expense.description,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    item.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(item.amount, style = MaterialTheme.typography.titleMedium)
        }
    }
}
