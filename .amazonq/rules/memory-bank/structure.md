# VCP 3DX Dashboard - Project Structure

## Directory Organization

### Root Level
```
vue-dashboard/
├── public/           # Static assets served directly
├── src/             # Source code directory
├── .amazonq/        # Amazon Q configuration and rules
├── index.html       # Main HTML entry point
├── package.json     # Project dependencies and scripts
├── vite.config.js   # Vite build configuration
└── INFORMATION_PANEL_README.md  # Feature documentation
```

### Source Code Structure (`src/`)
```
src/
├── assets/          # Static assets (images, styles)
├── components/      # Vue components (20+ specialized components)
├── composables/     # Vue 3 composition functions
├── App.vue         # Root application component
└── main.js         # Application entry point
```

## Core Components Architecture

### Grid Components (Data Display)
- **DataGrid.vue**: Base grid component with context menu support
- **PackageGrid.vue**: Digital Data Package management grid
- **PublicationGrid.vue**: Publication management grid
- **JobsGrid.vue**: Job monitoring and status tracking
- **DelegationStatusGrid.vue**: Delegation workflow status
- **ExchangeStatusGrid.vue**: Exchange process monitoring
- **SSCRiskGrid.vue**: Security risk assessment grid
- **ImportedDDPGrid.vue**: Imported package tracking
- **MDzipGrid.vue**: MD zip file management

### Dialog Components (User Interaction)
- **FormDialog.vue**: Generic form dialog wrapper
- **CreatePackageDialog.vue**: Package creation workflow
- **CreatePublicationDialog.vue**: Publication creation workflow
- **UploadDialog.vue**: File upload interface
- **GenerateDialog.vue**: Content generation interface
- **AlertDialog.vue**: Confirmation and alert dialogs

### Layout Components (UI Structure)
- **AppToolbar.vue**: Top navigation and actions
- **AppSidebar.vue**: Side navigation menu
- **AppSnackbar.vue**: Notification system
- **DashboardHome.vue**: Main dashboard view
- **LoginPage.vue**: Authentication interface
- **InformationPanel.vue**: Right-side detail panel

## Architectural Patterns

### Component Communication
- **Props Down**: Parent components pass data to children via props
- **Events Up**: Child components emit events to notify parents
- **Composables**: Shared logic through Vue 3 composition functions

### State Management
- **Local State**: Component-level reactive data
- **Composable State**: Shared state through useApi and useNotification
- **Event-Driven**: Component communication through custom events

### Data Flow Architecture
```
App.vue (Root)
├── AppToolbar.vue (Navigation)
├── AppSidebar.vue (Menu)
├── DashboardHome.vue (Main Content)
│   ├── Various Grid Components
│   └── Dialog Components
├── InformationPanel.vue (Detail View)
└── AppSnackbar.vue (Notifications)
```

## Key Relationships

### Grid-Dialog Pattern
- Grid components display data and handle row actions
- Dialog components handle create/edit operations
- Information panel provides detailed view/edit capabilities

### API Integration Pattern
- useApi composable centralizes HTTP requests
- Components consume API through composable functions
- Error handling and loading states managed consistently

### Notification Pattern
- useNotification composable manages user feedback
- Success/error messages displayed via AppSnackbar
- Consistent notification patterns across components