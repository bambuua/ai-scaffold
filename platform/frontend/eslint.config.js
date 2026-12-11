import js from '@eslint/js'
import ts from 'typescript-eslint'
import vue from 'eslint-plugin-vue'
export default [
  { ignores: ['dist/**', 'node_modules/**', 'test-results/**', 'playwright-report/**'] },
  js.configs.recommended,
  ...ts.configs.recommended,
  ...vue.configs['flat/essential'],
  { files: ['**/*.vue'], languageOptions: { parserOptions: { parser: ts.parser } } },
  { files: ['src/**/*.{ts,vue}'], languageOptions: { globals: { window: 'readonly', document: 'readonly', fetch: 'readonly', Headers: 'readonly', FormData: 'readonly', URL: 'readonly', URLSearchParams: 'readonly', File: 'readonly', RequestInit: 'readonly', HeadersInit: 'readonly', Event: 'readonly' } }, rules: { '@typescript-eslint/no-unused-vars': ['error', { argsIgnorePattern: '^_', varsIgnorePattern: '^_' }], 'vue/multi-word-component-names': ['error', { ignores: ['App'] }] } },
]
