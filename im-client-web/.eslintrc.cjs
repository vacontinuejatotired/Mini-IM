/**
 * Mini-IM 前端 ESLint 配置
 * Vue 3 + Prettier 集成
 */
module.exports = {
  root: true,
  env: {
    browser: true,
    es2022: true,
    node: true,
  },
  extends: [
    'eslint:recommended',
    'plugin:vue/vue3-recommended',
    'plugin:prettier/recommended',
  ],
  parserOptions: {
    ecmaVersion: 'latest',
    sourceType: 'module',
  },
  plugins: ['vue'],
  rules: {
    // 允许 console.warn / console.error（用于日志输出）
    'no-console': ['warn', { allow: ['warn', 'error'] }],
    // Vue 组件名用多单词（排除根组件 App）
    'vue/multi-word-component-names': ['error', { ignores: ['App'] }],
    // 模板中属性值用双引号
    'vue/html-quotes': ['error', 'double'],
    // 禁止 v-for 和 v-if 在同一元素上
    'vue/no-use-v-if-with-v-for': 'error',
    // 未使用变量仅警告
    'no-unused-vars': ['warn', { argsIgnorePattern: '^_' }],
    // prettier 规则冲突由 eslint-plugin-prettier 处理
  },
}
