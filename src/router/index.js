import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    path: '/',
    redirect: '/login'
  },
  {
    path: '/login',
    name: 'Login',
    component: () => import('../components/LoginPage.vue'),
    meta: { requiresAuth: false }
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('../components/RegisterPage.vue'),
    meta: { requiresAuth: false }
  },
  {
    path: '/forgot-password',
    name: 'ForgotPassword',
    component: () => import('../components/ForgotPasswordPage.vue'),
    meta: { requiresAuth: false }
  },
  {
    path: '/reset-password',
    name: 'ResetPassword',
    component: () => import('../components/ResetPasswordPage.vue'),
    meta: { requiresAuth: false }
  },
  {
    path: '/programs',
    name: 'Programs',
    component: () => import('../components/ProgramSelectPage.vue'),
    meta: { requiresAuth: true }
  },
  {
    path: '/dashboard',
    name: 'Dashboard',
    component: () => import('../components/DashboardLayout.vue'),
    meta: { requiresAuth: true, requiresProgram: true }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// Navigation guard
router.beforeEach((to, from, next) => {
  // Local DB login only: a VCP JWT means the user is logged in.
  // The program is chosen after login on the Programs page.
  const isLoggedIn = !!localStorage.getItem('authToken')
  const hasProgram = !!localStorage.getItem('programId')

  if (to.meta.requiresAuth && !isLoggedIn) {
    // Keep an email link (e.g. /dashboard?admin=programs&purge=...) so it opens after sign-in
    if (to.path === '/dashboard' && Object.keys(to.query || {}).length) {
      sessionStorage.setItem('vcpAfterLogin', to.fullPath)
    }
    next({ name: 'Login' })
  } else if (to.meta.requiresProgram && !hasProgram) {
    next({ name: 'Programs' })
  } else if (to.meta.requiresAuth === false && isLoggedIn && to.name !== 'Login') {
    // Allow logged-in users to visit register/forgot pages
    next()
  } else if (to.name === 'Login' && isLoggedIn) {
    next({ name: hasProgram ? 'Dashboard' : 'Programs' })
  } else {
    next()
  }
})

export default router
