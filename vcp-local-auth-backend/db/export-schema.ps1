# Generates db\jbdta_vcp_schema.sql from the current database:
#   - CREATE DATABASE + every table, PK, FK, index, default (schema only, no business data)
#   - reference data needed to run the app: Roles, PackageStateTransitions
# Usage:  powershell -ExecutionPolicy Bypass -File db\export-schema.ps1 [-Server localhost] [-Database jbdta_vcp]
param(
    [string]$Server = "localhost",
    [string]$Database = "jbdta_vcp",
    [string]$OutFile = "$PSScriptRoot\jbdta_vcp_schema.sql"
)
$ErrorActionPreference = "Stop"
Import-Module SQLPS -DisableNameChecking -ErrorAction SilentlyContinue | Out-Null
[void][Reflection.Assembly]::LoadWithPartialName("Microsoft.SqlServer.Smo")

$srv = New-Object Microsoft.SqlServer.Management.Smo.Server $Server
$db  = $srv.Databases[$Database]
if (-not $db) { throw "Database $Database not found on $Server" }

$out = New-Object System.Text.StringBuilder
[void]$out.AppendLine("-- VCP database schema, generated $(Get-Date -Format s) from $Server/$Database")
[void]$out.AppendLine("IF DB_ID('$Database') IS NULL CREATE DATABASE [$Database];")
[void]$out.AppendLine("GO")
[void]$out.AppendLine("USE [$Database];")
[void]$out.AppendLine("GO")

# 1) Tables with PK / defaults / checks / indexes (FKs added after all tables exist)
$opt = New-Object Microsoft.SqlServer.Management.Smo.ScriptingOptions
$opt.IncludeIfNotExists = $true
$opt.DriAll = $false; $opt.DriPrimaryKey = $true; $opt.DriDefaults = $true; $opt.DriChecks = $true
$opt.DriUniqueKeys = $true; $opt.Indexes = $true; $opt.SchemaQualify = $true
$tables = $db.Tables | Where-Object { -not $_.IsSystemObject }
foreach ($t in $tables) {
    foreach ($line in $t.Script($opt)) { [void]$out.AppendLine($line); [void]$out.AppendLine("GO") }
}

# 2) Foreign keys
$fkOpt = New-Object Microsoft.SqlServer.Management.Smo.ScriptingOptions
$fkOpt.IncludeIfNotExists = $true; $fkOpt.SchemaQualify = $true
foreach ($t in $tables) {
    foreach ($fk in $t.ForeignKeys) {
        foreach ($line in $fk.Script($fkOpt)) { [void]$out.AppendLine($line); [void]$out.AppendLine("GO") }
    }
}

# 3) Reference data the app needs (only inserted when the table is empty)
$scripter = New-Object Microsoft.SqlServer.Management.Smo.Scripter $srv
$scripter.Options.ScriptSchema = $false
$scripter.Options.ScriptData = $true
foreach ($name in @("Roles", "PackageStateTransitions")) {
    $t = $db.Tables[$name]
    if (-not $t) { continue }
    [void]$out.AppendLine("IF NOT EXISTS (SELECT 1 FROM [dbo].[$name]) BEGIN")
    $identity = $t.Columns | Where-Object { $_.Identity }
    if ($identity) { [void]$out.AppendLine("SET IDENTITY_INSERT [dbo].[$name] ON;") }
    foreach ($line in $scripter.EnumScript($t.Urn)) {
        if ($line -match 'SET IDENTITY_INSERT') { continue }
        [void]$out.AppendLine($line)
    }
    if ($identity) { [void]$out.AppendLine("SET IDENTITY_INSERT [dbo].[$name] OFF;") }
    [void]$out.AppendLine("END")
    [void]$out.AppendLine("GO")
}

[IO.File]::WriteAllText($OutFile, $out.ToString(), (New-Object Text.UTF8Encoding $false))
Write-Output "Written: $OutFile ($($tables.Count) tables)"
