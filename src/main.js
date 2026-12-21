import { createApp } from 'vue'
import { createVuetify } from 'vuetify'
import * as components from 'vuetify/components'
import * as directives from 'vuetify/directives'
import 'vuetify/styles'
import '@mdi/font/css/materialdesignicons.css'
import App from './App.vue'
import router from './router'

const vuetify = createVuetify({
  components,
  directives,
  icons: { defaultSet: 'mdi' },
  theme: {
    defaultTheme: 'light',
    themes: {
      light: {
        colors: {
          primary:   '#005685',
          secondary: '#003c5a',
          accent:    '#54b3d6',
          success:   '#4CAF50',
          warning:   '#ffc107',
          error:     '#f44336'
        }
      }
    }
  }
})

createApp(App).use(vuetify).use(router).mount('#app')
