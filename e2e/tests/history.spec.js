// These tests need the seed data (see README)
const { test, expect } = require('@playwright/test')
const { login } = require('./steps')

test.beforeEach(async ({ page }) => {
  await login(page)
  await page.goto('/history')
  await expect(dataRows(page)).toHaveCount(20)
})

test('status filter shows only FAILED syncs', async ({ page }) => {
  // when
  await pick(page, 'Status', 'FAILED')

  // then
  await expect(dataRows(page).filter({ hasText: 'FAILED' })).toHaveCount(20)
})

test('connection filter shows only that connection', async ({ page }) => {
  // when
  await pick(page, 'Connection', 'Seed company 3')

  // then
  await expect(dataRows(page).filter({ hasText: 'Seed company 3' })).toHaveCount(20)
})

test('started by filter shows only MANUAL syncs', async ({ page }) => {
  // when
  await pick(page, 'Started by', 'MANUAL')

  // then
  await expect(dataRows(page).filter({ hasText: 'MANUAL' })).toHaveCount(20)
})

test('two filters work together', async ({ page }) => {
  // when
  await pick(page, 'Connection', 'Seed company 3')
  await pick(page, 'Status', 'FAILED')

  // then
  await expect(dataRows(page).filter({ hasText: 'Seed company 3' }).filter({ hasText: 'FAILED' })).toHaveCount(20)
})

test('dates without syncs show an empty message', async ({ page }) => {
  // when
  await page.getByLabel('To (UTC)').fill('2020-01-01')

  // then
  await expect(page.getByText('No syncs found.')).toBeVisible()
})

/** All table rows without the heading row. */
function dataRows(page) {
  return page.locator('tbody tr')
}

async function pick(page, filter, value) {
  await page.getByRole('combobox', { name: filter }).click()
  await page.getByRole('option', { name: value, exact: true }).click()
}
