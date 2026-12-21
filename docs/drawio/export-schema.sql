-- Schema export for the draw.io ER pages. Run each query into its own file:
--   sqlcmd -S localhost -E -d jbdta_vcp -W -h -1 -s "|" -Q "<query 1>" -o schema-columns.txt
--   sqlcmd -S localhost -E -d jbdta_vcp -W -h -1 -s "|" -Q "<query 2>" -o schema-fks.txt
-- Then run: node make-drawio.js

-- Query 1: columns (table | column | type | PK | FK)
SET NOCOUNT ON;
SELECT t.name, c.name,
       ty.name + CASE WHEN ty.name IN ('nvarchar','varchar','nchar','char')
                      THEN '(' + CASE WHEN c.max_length = -1 THEN 'max'
                                      ELSE CAST(CASE WHEN ty.name LIKE 'n%' THEN c.max_length / 2 ELSE c.max_length END AS varchar) END + ')'
                      ELSE '' END,
       CASE WHEN pk.column_id IS NOT NULL THEN 'PK' ELSE '' END,
       CASE WHEN fk.parent_column_id IS NOT NULL THEN 'FK' ELSE '' END
FROM sys.tables t
JOIN sys.columns c ON c.object_id = t.object_id
JOIN sys.types ty ON ty.user_type_id = c.user_type_id
LEFT JOIN (SELECT ic.object_id, ic.column_id FROM sys.indexes i
           JOIN sys.index_columns ic ON ic.object_id = i.object_id AND ic.index_id = i.index_id
           WHERE i.is_primary_key = 1) pk ON pk.object_id = t.object_id AND pk.column_id = c.column_id
LEFT JOIN (SELECT DISTINCT parent_object_id, parent_column_id FROM sys.foreign_key_columns) fk
       ON fk.parent_object_id = t.object_id AND fk.parent_column_id = c.column_id
ORDER BY t.name, c.column_id;

-- Query 2: foreign keys (child table | child column | parent table | parent column)
SET NOCOUNT ON;
SELECT tp.name, cp.name, tr.name, cr.name
FROM sys.foreign_key_columns fkc
JOIN sys.tables tp ON tp.object_id = fkc.parent_object_id
JOIN sys.columns cp ON cp.object_id = fkc.parent_object_id AND cp.column_id = fkc.parent_column_id
JOIN sys.tables tr ON tr.object_id = fkc.referenced_object_id
JOIN sys.columns cr ON cr.object_id = fkc.referenced_object_id AND cr.column_id = fkc.referenced_column_id
ORDER BY tp.name;
