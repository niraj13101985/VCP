# VCP 3DX Dashboard - Technology Stack

## Programming Languages and Versions

### Primary Languages
- **JavaScript (ES6+)**: Modern JavaScript with ES modules and async/await
- **Vue.js 3.4.0**: Progressive JavaScript framework with Composition API
- **HTML5**: Semantic markup with modern web standards
- **CSS3**: Styling with Vuetify component framework

## Core Dependencies

### Frontend Framework
- **Vue.js 3.4.0**: Core reactive framework
- **Vuetify 3.5.0**: Material Design component library
- **@mdi/font 7.4.47**: Material Design Icons

### HTTP and API
- **Axios 1.6.0**: Promise-based HTTP client for API requests
- **RESTful API**: Backend communication pattern

### Data Visualization
- **Chart.js 4.5.1**: Canvas-based charting library
- **vue-chartjs 5.3.3**: Vue.js wrapper for Chart.js integration

## Build System and Development Tools

### Build Configuration
- **Vite 5.0.0**: Fast build tool and development server
- **@vitejs/plugin-vue 5.0.0**: Vue.js support for Vite
- **vite-plugin-vuetify 2.0.0**: Vuetify integration plugin

### Development Server Configuration
```javascript
// vite.config.js
server: {
  host: '0.0.0.0',        // Allow external connections
  proxy: {
    '/api': 'http://localhost:8080',      // API proxy
    '/config': 'http://localhost:8080'    // Config proxy
  }
}
```

## Development Commands

### Package Management
```bash
npm install          # Install dependencies
npm run dev         # Start development server
npm run build       # Build for production
npm run preview     # Preview production build
```

### Development Workflow
- **Hot Module Replacement**: Instant updates during development
- **Proxy Configuration**: Backend API calls routed to localhost:8080
- **ES Module Support**: Modern import/export syntax

## Architecture Patterns

### Vue 3 Composition API
- **Composables**: Reusable logic functions (useApi, useNotification)
- **Reactive State**: Vue's reactivity system for data management
- **Lifecycle Hooks**: Component lifecycle management

### Component Architecture
- **Single File Components**: .vue files with template, script, and style
- **Props and Events**: Parent-child communication pattern
- **Slot-based Composition**: Flexible component layouts

### HTTP Client Configuration
- **Axios Interceptors**: Request/response transformation
- **Error Handling**: Centralized error management
- **CSRF Token Support**: Security token handling

## Development Environment

### Required Tools
- **Node.js**: JavaScript runtime (version compatible with Vite 5.0.0)
- **npm**: Package manager for dependency management
- **Modern Browser**: Chrome, Firefox, Safari, or Edge

### IDE Configuration
- **Vue Language Features**: Syntax highlighting and IntelliSense
- **ESLint Integration**: Code quality and style enforcement
- **Vite Plugin Support**: Build tool integration

## Production Considerations

### Build Optimization
- **Tree Shaking**: Unused code elimination
- **Code Splitting**: Lazy loading for performance
- **Asset Optimization**: Image and CSS optimization

### Browser Support
- **Modern Browsers**: ES6+ support required
- **Progressive Enhancement**: Graceful degradation for older browsers
- **Responsive Design**: Mobile-first approach with Vuetify