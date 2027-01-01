// Steps that many tests need
const { expect } = require('@playwright/test')

const USERNAME = process.env.E2E_USERNAME || 'admin'
const PASSWORD = process.env.E2E_PASSWORD

async function login(page) {
  await page.goto('/login')
  await page.getByLabel('Username').fill(USERNAME)
  await page.getByRole('textbox', { name: 'Password' }).fill(PASSWORD)
  await page.getByRole('button', { name: 'Login' }).click()
  await expect(page.getByRole('heading', { name: 'Connections' })).toBeVisible()
}

async function addConnection(page, name, path) {
  await page.getByRole('button', { name: 'Add connection' }).click()
  await page.getByLabel('Name').fill(name)
  await page.getByLabel('Base URL').fill(process.env.PARTNER_URL || 'http://fake-partner:9090')
  await page.getByLabel('Path').fill(path)
  await page.getByLabel('Sync automatically').uncheck({ force: true }) // the timer must not disturb the test
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(rowOf(page, name)).toBeVisible()
}

async function deleteConnection(page, name) {
  await page.goto('/')
  page.once('dialog', (dialog) => dialog.accept())
  await rowOf(page, name).getByRole('button', { name: 'Delete' }).click()
  await expect(rowOf(page, name)).toHaveCount(0)
}

/** The table row that has this text. */
function rowOf(page, text) {
  return page.getByRole('row').filter({ hasText: text })
}

module.exports = { login, addConnection, deleteConnection, rowOf }
