# Information Panel Implementation Test

## Features Implemented:

1. **Right-click Context Menu**: Added "Information" option to context menu in DataGrid
2. **Information Panel**: Created InformationPanel.vue component that slides in from the right
3. **View Restrictions**: Information panel only available for:
   - viewPackage (Digital Data Package DDP)
   - viewPublication (DDP Publication) 
   - distributePublication (Distribute DDP Publication to Supplier)
4. **Widget Logic**: Follows widget's `openPropertiesPageForImportDDP` logic:
   - PKG items use packages endpoint
   - PUB items use publications endpoint
   - Other items use generic objects endpoint
5. **Edit & Save**: Users can edit fields and save changes back to the server

## How to Test:

1. Navigate to one of the allowed views (Package, Publication, or Distribute Publication)
2. Right-click on any table row
3. Select "Information" from the context menu
4. Information panel should slide in from the right
5. Click "Edit" to modify fields
6. Click "Save" to persist changes
7. Panel should update the grid data and show success message

## Files Modified:

- `InformationPanel.vue` - New component for the right-side information panel
- `DataGrid.vue` - Added conditional Information context menu item
- `PackageGrid.vue` - Added showInfoAction prop and open-info event
- `PublicationGrid.vue` - Added showInfoAction prop and open-info event
- `App.vue` - Added information panel state and handlers

## Key Features:

- Responsive design with proper form validation
- Different sections for Package, Publication, and Imported DDP items
- Read-only and editable modes
- CSRF token handling for secure updates
- Error handling and user feedback
- Matches widget naming conventions (PKG/PUB detection)