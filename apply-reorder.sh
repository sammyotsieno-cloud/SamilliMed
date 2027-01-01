#!/bin/bash
# Smarter reorder quantities: based on how fast each product sells, with a cover you choose. Run from ~/SamilliMed.
set -e
python3 - <<'P'
b='app/src/main/java/org/samillimed/app/'
# 1. the sums
p=b+'data/inventory/InventoryAnalytics.kt'
s=open(p).read()
if 'perDay * targetDays * 1.2' not in s:
    a='    val target = maxOf(Math.ceil(perDay * targetDays).toLong(), reorderLevelBase)\n'
    assert s.count(a)==1, "InventoryAnalytics: target anchor"
    s=s.replace(a,'''    // Enough for targetDays of selling, plus 20% in case a week is busier. The reorder level only sets a
    // floor of twice the level, so an order never leaves a product right at the point where it is low again.
    val demand = Math.ceil(perDay * targetDays * 1.2).toLong()
    val target = maxOf(demand, reorderLevelBase * 2)
''',1)
    open(p,'w').write(s)
# 2. the screen
p=b+'ui/inventory/ReorderScreen.kt'
s=open(p).read()
if 'reorder_cover' not in s:
    def rep(a,bb):
        global s
        assert s.count(a)==1, "ReorderScreen anchor: "+a[:50]
        s=s.replace(a,bb,1)
    rep('    val suggestedBase: Long,\n)','    val suggestedBase: Long,\n    val soldBase: Long = 0L,\n    val days: Int = 0,\n)')
    rep('    var confirmRefresh by remember { mutableStateOf(false) }\n','''    var confirmRefresh by remember { mutableStateOf(false) }
    val coverPrefs = remember { context.getSharedPreferences("reorder_cover_${FacilityScope.facilityId}", Context.MODE_PRIVATE) }
    var cover by remember { mutableStateOf(coverPrefs.getInt("reorder_cover", 30)) }
''')
    rep('remember(catalog.products, batches, thisStats, lastStats) {','remember(catalog.products, batches, thisStats, lastStats, cover) {')
    rep('suggestedReorderBase(sold[p.id] ?: 0L, daysObserved, onHand, 14, level)','suggestedReorderBase(sold[p.id] ?: 0L, daysObserved, onHand, cover, level)')
    rep('Triple(ReorderRow(p, onHand, false, suggested), qualifies, p.id)','Triple(ReorderRow(p, onHand, false, suggested, sold[p.id] ?: 0L, daysObserved), qualifies, p.id)')
    rep('ReorderRow(row.product, row.onHandBase, !qualifies, row.suggestedBase)','ReorderRow(row.product, row.onHandBase, !qualifies, row.suggestedBase, row.soldBase, row.days)')
    rep('                TextButton(onClick = { confirmRefresh = true }, modifier = Modifier.padding(start = 12.dp)) {','''                Text(
                    text = "How many days of selling should an order cover? The suggested quantity is worked out from how fast each product sold in the last weeks.",
                    color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp),
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(7, 14, 30, 45).forEach { d ->
                        InvChip("$d days", d == cover) { cover = d; coverPrefs.edit().putInt("reorder_cover", d).apply() }
                    }
                }
                TextButton(onClick = { confirmRefresh = true }, modifier = Modifier.padding(start = 12.dp)) {''')
    rep('    var text by remember(p.id) { mutableStateOf(qty.toString()) }','    var text by remember(p.id, row.suggestedBase, unit.name) { mutableStateOf(qty.toString()) }')
    a='''        Text(why, color = if (row.onHandBase <= 0L) c.urgent else c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
'''
    rep(a,a+'''        if (row.days > 0) {
            Text(
                if (row.soldBase > 0L) "Sold ${formatMixedUnits(row.soldBase, p.units)} in the last ${row.days} days"
                else "No sales in the last ${row.days} days. Suggested from the reorder level.",
                color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp),
            )
        }
''')
    open(p,'w').write(s)
print("ok")
P
echo "Done. Next: git status --short, then commit and push."
