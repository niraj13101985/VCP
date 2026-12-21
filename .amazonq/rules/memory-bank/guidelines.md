# VCP 3DX Dashboard - Development Guidelines

## Code Quality Standards

### File Structure and Organization
- **Single File Components**: Use .vue files with clear separation of template, script, and style sections
- **Composables Directory**: Place reusable logic in `src/composables/` with descriptive names (useApi, useNotification)
- **Component Naming**: Use PascalCase for component files (AppToolbar.vue, DataGrid.vue)
- **Function Naming**: Use camelCase for functions and variables (showSuccess, baseUrl, securityContext)

### Import and Export Patterns
- **Named Exports**: Use named exports for composables: `export function useNotification()`
- **Default Exports**: Use default exports for configuration: `export default defineConfig()`
- **Destructuring Imports**: Import specific items: `import { createApp } from 'vue'`
- **Wildcard Imports**: Use for component libraries: `import * as components from 'vuetify/components'`

### Code Formatting Standards
- **Consistent Spacing**: Use 2-space indentation throughout the codebase
- **Object Formatting**: Multi-line objects with trailing properties on separate lines
- **String Literals**: Use single quotes for strings consistently
- **Arrow Functions**: Prefer arrow functions for inline callbacks and composable methods

## Semantic Patterns and Architecture

### Vue 3 Composition API Patterns
- **Composable Structure**: Return reactive refs and methods as objects: `return { snackbar, showSuccess, showError, showWarning }`
- **Reactive State**: Use `ref()` for reactive primitive values: `const snackbar = ref({ show: false, message: '', color: 'success' })`
- **Function Parameters**: Accept configuration parameters in composables: `useApi(baseUrl, securityContext)`
- **Method Chaining**: Return API methods as object for clean usage: `return { get, post, put, postForm }`

### HTTP Client and API Patterns
- **Axios Configuration**: Create axios instances with timeout settings: `const api = axios.create({ timeout: 300000 })`
- **Header Management**: Centralize common headers in composables with SecurityContext pattern
- **HTTP Methods**: Provide specific methods for different content types (post for JSON, postForm for FormData)
- **URL Construction**: Use template literals for dynamic URLs: `${baseUrl}${path}`

### Vuetify Integration Patterns
- **Theme Configuration**: Define custom color palette with primary, secondary, accent, success, warning, error
- **Component Registration**: Import all Vuetify components and directives: `components, directives`
- **Icon Integration**: Use Material Design Icons with defaultSet configuration: `icons: { defaultSet: 'mdi' }`
- **CSS Imports**: Import Vuetify styles and icon fonts in main.js entry point

### Configuration and Build Patterns
- **Vite Configuration**: Use defineConfig wrapper for type safety and IntelliSense
- **Development Server**: Configure host as '0.0.0.0' for external access during development
- **Proxy Setup**: Route API calls through development proxy to avoid CORS issues
- **Plugin Integration**: Use minimal plugin configuration: `plugins: [vue()]`

## Internal API Usage and Conventions

### Composable API Design
```javascript
// Standard composable pattern
export function useNotification() {
  const state = ref(initialValue)
  
  const method1 = (param) => {
    // Implementation
  }
  
  const method2 = (param) => {
    // Implementation
  }
  
  return { state, method1, method2 }
}
```

### HTTP Client Usage
```javascript
// API composable with security context
export function useApi(baseUrl, securityContext) {
  const headers = {
    'SecurityContext': securityContext,
    'Content-Type': 'application/json'
  }
  
  const get = (path, params = {}) =>
    api.get(`${baseUrl}${path}`, { headers, params })
}
```

### Notification System Pattern
```javascript
// Consistent notification state structure
const snackbar = ref({ 
  show: false, 
  message: '', 
  color: 'success' 
})

// Semantic method naming for different message types
const showSuccess = (message) => {
  snackbar.value = { show: true, message, color: 'success' }
}
```

## Frequently Used Code Idioms

### Object Spread for Headers
- **Pattern**: `{ headers: { ...headers, ...extraHeaders } }`
- **Usage**: Merge default headers with additional headers in API calls

### Template Literal URLs
- **Pattern**: `${baseUrl}${path}`
- **Usage**: Construct API endpoints dynamically

### Reactive State Updates
- **Pattern**: `snackbar.value = { show: true, message, color: 'success' }`
- **Usage**: Update reactive state with new object assignment

### Configuration Objects
- **Pattern**: Multi-line object configuration with logical grouping
- **Usage**: Vuetify theme configuration, axios client setup

## Development Standards Summary

1. **Consistency**: Maintain consistent naming conventions and file organization
2. **Composability**: Use Vue 3 Composition API for reusable logic
3. **Type Safety**: Leverage Vite's defineConfig for configuration
4. **Security**: Include SecurityContext headers in all API requests
5. **User Experience**: Implement consistent notification patterns
6. **Development Experience**: Configure proper proxying and hot reload