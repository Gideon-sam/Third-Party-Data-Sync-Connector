const { defineConfig } = require('@playwright/test')

module.exports = defineConfig({
  testDir: './tests',
  // A full sync takes about 1 minute, because we call the partner only once every 1.1 seconds
  timeout: 180000,
  // One test at a time, and no second chance: a flaky test must be seen
  workers: 1,
  retries: 0,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env.BASE_URL || 'http://localhost:3000',
    screenshot: 'only-on-failure',
  },
})
