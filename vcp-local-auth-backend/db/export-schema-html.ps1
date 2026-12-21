# Generates db\jbdta_vcp_schema.html - a browsable DB design document built from the live database:
# tables grouped by area, columns (type, null, default, PK/FK/identity/computed), indexes,
# relationships, row counts and a Mermaid ER diagram.
# Usage:  powershell -ExecutionPolicy Bypass -File db\export-schema-html.ps1 [-Server localhost] [-Database jbdta_vcp]
param(
    [string]$Server = "localhost",
    [string]$Database = "jbdta_vcp",
    [string]$OutFile = "$PSScriptRoot\jbdta_vcp_schema.html"
)
$ErrorActionPreference = "Stop"

function Q([string]$sql) {
    $cn = New-Object System.Data.SqlClient.SqlConnection "Server=$Server;Database=$Database;Integrated Security=True;TrustServerCertificate=True"
    $cn.Open()
    try {
        $cmd = $cn.CreateCommand(); $cmd.CommandText = $sql; $cmd.CommandTimeout = 120
        $dt = New-Object System.Data.DataTable
        (New-Object System.Data.SqlClient.SqlDataAdapter $cmd).Fill($dt) | Out-Null
        return ,$dt
    } finally { $cn.Close() }
}
function HtmlEnc([object]$s) { if ($null -eq $s -or $s -is [DBNull]) { return "" } [System.Net.WebUtility]::HtmlEncode([string]$s) }

$columns = Q @"
SELECT t.name AS TableName, c.column_id, c.name AS ColName,
       ty.name AS TypeName, c.max_length, c.precision, c.scale, c.is_nullable, c.is_identity, c.is_computed,
       dc.definition AS DefaultDef, cc.definition AS ComputedDef,
       CASE WHEN pk.column_id IS NULL THEN 0 ELSE 1 END AS IsPK
FROM sys.tables t
JOIN sys.columns c ON c.object_id = t.object_id
JOIN sys.types ty ON ty.user_type_id = c.user_type_id
LEFT JOIN sys.default_constraints dc ON dc.parent_object_id = t.object_id AND dc.parent_column_id = c.column_id
LEFT JOIN sys.computed_columns cc ON cc.object_id = t.object_id AND cc.column_id = c.column_id
LEFT JOIN (SELECT ic.object_id, ic.column_id FROM sys.indexes i
           JOIN sys.index_columns ic ON ic.object_id = i.object_id AND ic.index_id = i.index_id
           WHERE i.is_primary_key = 1) pk ON pk.object_id = t.object_id AND pk.column_id = c.column_id
WHERE t.is_ms_shipped = 0
ORDER BY t.name, c.column_id
"@

$fks = Q @"
SELECT fk.name AS FkName, tp.name AS FromTable, cp.name AS FromCol, tr.name AS ToTable, cr.name AS ToCol,
       fk.delete_referential_action_desc AS OnDelete
FROM sys.foreign_keys fk
JOIN sys.foreign_key_columns fkc ON fkc.constraint_object_id = fk.object_id
JOIN sys.tables tp ON tp.object_id = fk.parent_object_id
JOIN sys.columns cp ON cp.object_id = fkc.parent_object_id AND cp.column_id = fkc.parent_column_id
JOIN sys.tables tr ON tr.object_id = fk.referenced_object_id
JOIN sys.columns cr ON cr.object_id = fkc.referenced_object_id AND cr.column_id = fkc.referenced_column_id
ORDER BY tp.name, fk.name
"@

$indexes = Q @"
SELECT t.name AS TableName, i.name AS IndexName, i.is_unique, i.is_primary_key, i.type_desc,
       STRING_AGG(c.name, ', ') WITHIN GROUP (ORDER BY ic.key_ordinal) AS Cols
FROM sys.indexes i
JOIN sys.tables t ON t.object_id = i.object_id
JOIN sys.index_columns ic ON ic.object_id = i.object_id AND ic.index_id = i.index_id AND ic.is_included_column = 0
JOIN sys.columns c ON c.object_id = ic.object_id AND c.column_id = ic.column_id
WHERE t.is_ms_shipped = 0 AND i.name IS NOT NULL
GROUP BY t.name, i.name, i.is_unique, i.is_primary_key, i.type_desc
ORDER BY t.name, i.is_primary_key DESC, i.name
"@

$counts = Q @"
SELECT t.name AS TableName, SUM(p.rows) AS RowCnt
FROM sys.tables t JOIN sys.partitions p ON p.object_id = t.object_id AND p.index_id IN (0,1)
WHERE t.is_ms_shipped = 0 GROUP BY t.name
"@

# Logical areas (tables not listed fall into "Other")
$areas = [ordered]@{
    "Users &amp; Security"         = @("Users","Roles","Permissions","Sessions","PasswordResetTokens","AuditLog","AppSettings")
    "Programs &amp; Access"        = @("Programs","ProgramUserGroups","ProgramUserGroupMembers","ProgramPurgeRequests","ProgramPurgeHistory","PurgeApproverMembers","ChatMessages")
    "DDP Packages"                 = @("Packages","PackageContents","PackageFiles","PackageHistory","PackageWorkflow","PackageStateTransitions","PackagePLMEnvironments")
    "Approvals &amp; User Groups"  = @("ApprovalRoutes","ApprovalTasks","UserGroups","UserGroupMembers")
    "Exchange (MFTS)"              = @("PackageExchangeStatus")
    "Supplier Packages (SDDP)"     = @("SupplierPackages","SupplierPackageFiles","SupplierPackageHistory")
    "PLM Environments"             = @("PLMEnvironments","PurgeRequests","PurgeHistory")
}
$descriptions = @{
    Users = "Local VCP accounts (login, role, lockout)."; Roles = "viewer / creator / leader / admin / sysadmin."
    Permissions = "RBAC: permission key -&gt; allowed roles."; Sessions = "Login sessions behind each JWT (revocation, expiry)."
    PasswordResetTokens = "One-time password reset links."; AuditLog = "Security / admin audit trail."
    AppSettings = "Key/value settings generated at runtime (e.g. NAF check-in key)."
    Programs = "Boeing Programs (workspaces). All DDP/SDDP data belongs to one program."
    ProgramUserGroups = "One '<Program>-User-Group' per program."; ProgramUserGroupMembers = "Users with access to a program."
    ProgramPurgeRequests = "Purge approval workflow for programs inactive 180+ days."; ProgramPurgeHistory = "Status, membership and purge history per program."
    PurgeApproverMembers = "Program-Purge-Approvers: sysadmins who get inactive-program emails and decide purges."
    ChatMessages = "Chat between users online in the same program (Kind: msg or close). Deleted when both users close the chat."
    Packages = "DDP - Digital Data Package (name DDP-#########)."; PackageContents = "Parts / models added to a DDP, each linked to its PLM environment."
    PackageFiles = "Attachments and NAF checked-in 3DXML/STEP files."; PackageHistory = "Per-package activity log."
    PackageWorkflow = "State changes (Draft -&gt; In Work -&gt; In Approval -&gt; Released -&gt; Exchange)."; PackageStateTransitions = "Allowed state transitions (reference data)."
    PackagePLMEnvironments = "Source PLM environments selected for a DDP (multi-source)."
    ApprovalRoutes = "Approval route on a DDP."; ApprovalTasks = "One task per approver on a route."
    UserGroups = "Approval / Notify groups, per program, owned by their creator."; UserGroupMembers = "Members of a user group."
    PackageExchangeStatus = "DDP export to supplier via MFTS and its delivery status."
    SupplierPackages = "SDDP - Supplier Digital Data Package (name SDDP-#########)."; SupplierPackageFiles = "Files of an SDDP."; SupplierPackageHistory = "SDDP activity log."
    PLMEnvironments = "3DX / MBSE servers (seeded from application.properties)."
    PurgeRequests = "Legacy per-environment purge (no longer used)."; PurgeHistory = "Legacy per-environment purge history (no longer used)."
}

$allTables = @($columns | Select-Object -ExpandProperty TableName -Unique)
$listed = $areas.Values | ForEach-Object { $_ }
$other = @($allTables | Where-Object { $listed -notcontains $_ })
if ($other.Count) { $areas["Other"] = $other }

$rowMap = @{}; foreach ($r in $counts) { $rowMap[$r.TableName] = [int64]$r.RowCnt }
$fkByCol = @{}; foreach ($f in $fks) { $fkByCol["$($f.FromTable).$($f.FromCol)"] = $f }

function TypeText($c) {
    $t = $c.TypeName; $len = [int]$c.max_length
    if ($t -in @("nvarchar","nchar")) { if ($len -eq -1) { return "$t(max)" } return "$t($([int]($len/2)))" }
    if ($t -in @("varchar","char","varbinary","binary")) { if ($len -eq -1) { return "$t(max)" } return "$t($len)" }
    if ($t -in @("decimal","numeric")) { return "$t($($c.precision),$($c.scale))" }
    return $t
}

# -- Mermaid ER diagrams: one per area, so each one stays narrow enough to read --
# Logical (not enforced) links used by the app
$logical = @(
    @("Programs","Packages","ProgramId"), @("Programs","SupplierPackages","ProgramId"), @("Programs","UserGroups","ProgramId"),
    @("PLMEnvironments","PackageContents","PLMEnvironmentId"), @("Packages","PackagePLMEnvironments","PackageId"),
    @("Users","ProgramUserGroupMembers","UserId"), @("Users","Packages","CreatedBy"),
    @("Programs","ChatMessages","ProgramId"), @("Users","ChatMessages","SenderId"), @("Users","ChatMessages","RecipientId")
)
# Each relation: parent table, child table, child column, is-logical
$rels = New-Object System.Collections.ArrayList
foreach ($f in $fks) { [void]$rels.Add(@($f.ToTable, $f.FromTable, $f.FromCol, $false)) }
foreach ($l in $logical) {
    if (($allTables -contains $l[0]) -and ($allTables -contains $l[1]) -and -not $fkByCol.ContainsKey("$($l[1]).$($l[2])")) {
        [void]$rels.Add(@($l[0], $l[1], $l[2], $true))
    }
}

# Entity block: PK + FK columns for the area's own tables, PK only for tables from other areas
function EntityBlock([string]$tn, [bool]$full) {
    $b = "  $tn {`n"
    if ($full) {
        $cols = $columns | Where-Object { $_.TableName -eq $tn -and ($_.IsPK -eq 1 -or $fkByCol.ContainsKey("$tn.$($_.ColName)")) }
    } else {
        $cols = $columns | Where-Object { $_.TableName -eq $tn -and $_.IsPK -eq 1 }
    }
    foreach ($c in $cols) {
        $tag = if ($c.IsPK -eq 1) { "PK" } else { "FK" }
        $b += "    $($c.TypeName) $($c.ColName) $tag`n"
    }
    return $b + "  }`n"
}

$erByArea = [ordered]@{}
$erExternal = @{}
foreach ($area in $areas.Keys) {
    $own = @($areas[$area] | Where-Object { $allTables -contains $_ })
    if (-not $own.Count) { continue }
    $mine = @($rels | Where-Object { ($own -contains $_[0]) -or ($own -contains $_[1]) })
    $ext = @($mine | ForEach-Object { $_[0]; $_[1] } | Where-Object { $own -notcontains $_ } | Select-Object -Unique)
    $d = "erDiagram`n"
    foreach ($tn in $own) { $d += EntityBlock $tn $true }
    foreach ($tn in $ext) { $d += EntityBlock $tn $false }
    foreach ($r in $mine) {
        $line = if ($r[3]) { "||..o{" } else { "||--o{" }
        $lbl = if ($r[3]) { "$($r[2]) (logical)" } else { $r[2] }
        $d += "  $($r[0]) $line $($r[1]) : `"$lbl`"`n"
    }
    $erByArea[$area] = $d
    $erExternal[$area] = $ext
}

# -- HTML --
$sb = New-Object System.Text.StringBuilder
$totalCols = $columns.Rows.Count
$header = [IO.File]::ReadAllText("$PSScriptRoot\schema-header.html").Replace('__DB__', $Database).Replace('__SRV__', $Server).Replace('__DATE__', (Get-Date -Format "yyyy-MM-dd HH:mm"))
[void]$sb.AppendLine($header)
foreach ($area in $areas.Keys) {
    [void]$sb.AppendLine("<div class='area'>$area</div>")
    foreach ($tn in $areas[$area]) {
        if ($allTables -notcontains $tn) { continue }
        [void]$sb.AppendLine("<a href='#t-$tn' data-t='$($tn.ToLower())'>$tn<span>$($rowMap[$tn])</span></a>")
    }
}
[void]$sb.AppendLine("</nav><main>")
[void]$sb.AppendLine("<div class='stats'><div class='stat'><b>$($allTables.Count)</b>tables</div><div class='stat'><b>$totalCols</b>columns</div><div class='stat'><b>$($fks.Rows.Count)</b>foreign keys</div><div class='stat'><b>$($indexes.Rows.Count)</b>indexes</div></div>")

[void]$sb.AppendLine("<h3 class='areah'>Entity-Relationship Diagrams</h3>")
[void]$sb.AppendLine("<div class='legend'>One diagram per area. Solid lines = enforced foreign keys; dotted lines = logical links used by the application (not enforced in SQL). Grey tables belong to another area. Only key columns are shown; see each table below for all columns. Use the buttons to fit the diagram to the page or show it at full size (scroll sideways).</div>")
$i = 0
foreach ($area in $erByArea.Keys) {
    $i++
    [void]$sb.AppendLine("<div class='er' id='er-$i' data-external='$(($erExternal[$area]) -join ',')'><div class='er-head'><b>$area</b><span class='er-btns'><button onclick=""erFit('er-$i',true)"">Fit to width</button><button onclick=""erFit('er-$i',false)"">Full size</button></span></div><div class='er-body'><pre class='mermaid'>")
    [void]$sb.AppendLine((HtmlEnc $erByArea[$area]))
    [void]$sb.AppendLine("</pre></div></div>")
}

foreach ($area in $areas.Keys) {
    [void]$sb.AppendLine("<h3 class='areah'>$area</h3>")
    foreach ($tn in $areas[$area]) {
        if ($allTables -notcontains $tn) { continue }
        [void]$sb.AppendLine("<div class='card' id='t-$tn' data-t='$($tn.ToLower())'><h2>$tn</h2>")
        if ($descriptions[$tn]) { [void]$sb.AppendLine("<div class='desc'>$(HtmlEnc $descriptions[$tn])</div>") }
        [void]$sb.AppendLine("<div class='sub'><h4>Columns</h4><table><tr><th>#</th><th>Column</th><th>Type</th><th>Null</th><th>Default / Computed</th><th>Keys</th><th>References</th></tr>")
        foreach ($c in ($columns | Where-Object { $_.TableName -eq $tn })) {
            $keys = ""
            if ($c.IsPK -eq 1) { $keys += "<span class='tag pk'>PK</span>" }
            $f = $fkByCol["$tn.$($c.ColName)"]
            if ($f) { $keys += "<span class='tag fk'>FK</span>" }
            if ($c.is_identity) { $keys += "<span class='tag id'>IDENTITY</span>" }
            if ($c.is_computed) { $keys += "<span class='tag cp'>COMPUTED</span>" }
            $def = if ($c.is_computed) { $c.ComputedDef } else { $c.DefaultDef }
            $ref = if ($f) { "<a class='ref' href='#t-$($f.ToTable)'>$($f.ToTable).$($f.ToCol)</a>" + $(if ($f.OnDelete -ne 'NO_ACTION') { " <span style='color:#999'>(on delete $($f.OnDelete.ToLower()))</span>" } else { "" }) } else { "" }
            $null_ = if ($c.is_nullable) { "yes" } else { "<span class='nn'>NOT NULL</span>" }
            [void]$sb.AppendLine("<tr><td>$($c.column_id)</td><td class='mono'><b>$(HtmlEnc $c.ColName)</b></td><td class='mono'>$(TypeText $c)</td><td>$null_</td><td class='mono'>$(HtmlEnc $def)</td><td>$keys</td><td>$ref</td></tr>")
        }
        [void]$sb.AppendLine("</table>")

        $ix = @($indexes | Where-Object { $_.TableName -eq $tn })
        if ($ix.Count) {
            [void]$sb.AppendLine("<h4>Indexes</h4><table><tr><th>Name</th><th>Columns</th><th>Type</th></tr>")
            foreach ($ixRow in $ix) {
                $kind = if ($ixRow.is_primary_key) { "PRIMARY KEY" } elseif ($ixRow.is_unique) { "UNIQUE" } else { "INDEX" }
                [void]$sb.AppendLine("<tr><td class='mono'>$(HtmlEnc $ixRow.IndexName)</td><td class='mono'>$(HtmlEnc $ixRow.Cols)</td><td>$kind - $($ixRow.type_desc.ToLower())</td></tr>")
            }
            [void]$sb.AppendLine("</table>")
        }

        $refBy = @($fks | Where-Object { $_.ToTable -eq $tn })
        if ($refBy.Count) {
            [void]$sb.AppendLine("<h4>Referenced by</h4><table><tr><th>Table</th><th>Column</th><th>On delete</th></tr>")
            foreach ($r in $refBy) { [void]$sb.AppendLine("<tr><td><a class='ref' href='#t-$($r.FromTable)'>$($r.FromTable)</a></td><td class='mono'>$($r.FromCol) -&gt; $($r.ToCol)</td><td>$($r.OnDelete.ToLower())</td></tr>") }
            [void]$sb.AppendLine("</table>")
        }
        [void]$sb.AppendLine("</div></div>")
    }
}

[void]$sb.AppendLine([IO.File]::ReadAllText("$PSScriptRoot\schema-footer.html"))

[IO.File]::WriteAllText($OutFile, $sb.ToString(), (New-Object Text.UTF8Encoding $false))
Write-Output "Written: $OutFile ($($allTables.Count) tables, $totalCols columns, $($fks.Rows.Count) FKs)"
