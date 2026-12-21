/* ---------------------------------------------------------------------------
   Test data: one SDDP in program JBDTA, owned by user 3460654 (Niraj Pandey).
   Run:  sqlcmd -S localhost -E -d jbdta_vcp -i create-test-sddp.sql
   Inserts only. Safe to run again: it does nothing if the test SDDP already exists.
   Remove it later with: DELETE FROM SupplierPackageHistory WHERE SupplierPackageId = <Id>;
                         DELETE FROM SupplierPackages WHERE Id = <Id>;
   --------------------------------------------------------------------------- */
SET NOCOUNT ON;
SET XACT_ABORT ON;
-- Required for tables with computed or indexed columns (SupplierPackages.Name); sqlcmd turns it off by default
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;

DECLARE @Title     nvarchar(200) = N'TEST SDDP - Wing Rib Assembly (sample)';
DECLARE @UserName  nvarchar(100) = N'3460654';
DECLARE @ProgramId uniqueidentifier = (SELECT Id FROM Programs WHERE Code = 'JBDTA' AND Status = 'Active');
DECLARE @UserId    uniqueidentifier = (SELECT Id FROM Users WHERE Username = @UserName);
DECLARE @Owner     nvarchar(100) = (SELECT LTRIM(RTRIM(ISNULL(FirstName, '') + ' ' + ISNULL(LastName, ''))) FROM Users WHERE Id = @UserId);

IF @ProgramId IS NULL BEGIN RAISERROR('Program JBDTA not found or not Active.', 16, 1); RETURN; END
IF @UserId    IS NULL BEGIN RAISERROR('User %s not found.', 16, 1, @UserName); RETURN; END

IF EXISTS (SELECT 1 FROM SupplierPackages WHERE Title = @Title AND ProgramId = @ProgramId)
BEGIN
    PRINT 'Test SDDP already exists - nothing inserted.';
END
ELSE
BEGIN
    BEGIN TRANSACTION;
    DECLARE @Id uniqueidentifier = NEWID();

    -- Name (SDDP-#########), SeqNo, Revision, CreatedAt and UpdatedAt are filled by the table
    INSERT INTO SupplierPackages
        (Id, Title, Owner, CreatedBy, ProgramId, ImportStatus,
         PackageFileName, SourceFiles, ManifestFiles, ConsumingApp, Sender)
    VALUES
        (@Id, @Title, @Owner, @UserId, @ProgramId, N'Pending',
         N'TEST_SDDP_WingRib.zip',
         N'sources/WingRib_Assembly.stp, sources/WingRib_Drawing.pdf',
         N'DigitalDataPackage.xml',
         N'3DX 2026x',
         N'JAXA');

    INSERT INTO SupplierPackageHistory (SupplierPackageId, Action, Detail, UserName, CreatedAt)
    VALUES (@Id, N'CREATED',
            N'Test SDDP created by SQL script for program JBDTA (owner ' + @Owner + N')',
            @Owner, GETUTCDATE());

    COMMIT TRANSACTION;
    PRINT 'Test SDDP inserted.';
END

-- Show the test SDDP
SELECT sp.Name, sp.Title, sp.Owner, u.Username AS OwnerUsername, p.Code AS Program,
       sp.ImportStatus, sp.Sender, sp.ConsumingApp, sp.PackageFileName, sp.CreatedAt, sp.Id
FROM SupplierPackages sp
LEFT JOIN Users u ON u.Id = sp.CreatedBy
LEFT JOIN Programs p ON p.Id = sp.ProgramId
WHERE sp.Title = @Title;
