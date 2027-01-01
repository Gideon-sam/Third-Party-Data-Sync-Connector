const { test, expect } = require('@playwright/test')
const { login, addConnection, deleteConnection, rowOf } = require('./steps')

test('add a connection, map it, sync it and see it in the history', async ({ page }) => {
  // given: a new connection with two mapped fields
  const name = 'Good partner ' + Date.now()
  await login(page)
  await addConnection(page, name, '/customers')
  await rowOf(page, name).getByRole('link', { name: 'Mapping' }).click()
  await page.getByRole('button', { name: 'Add row' }).click()
  await page.getByRole('combobox', { name: 'Partner field' }).last().click()
  await page.getByRole('option', { name: 'full_name' }).click()
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(page.getByText('Saved', { exact: true })).toBeVisible()

  // when: we press Sync now
  await page.getByRole('link', { name: 'Dashboard' }).click()
  await rowOf(page, name).getByRole('button', { name: 'Sync now' }).click()

  // then: it runs, it ends, and it is in the history
  await expect(page.getByText('Syncing records...')).toBeVisible()
  await expect(page.getByText('Records synced')).toBeVisible({ timeout: 150000 })
  await expect(page.getByText('5000 created, 0 updated, 0 unchanged, 0 bad')).toBeVisible()
  await page.getByRole('link', { name: 'Sync history' }).click()
  await expect(rowOf(page, name)).toContainText('DONE')

  await deleteConnection(page, name)
})

test('a failed sync shows the reason and can be tried again', async ({ page }) => {
  // given: a path that the partner does not have, so it answers 404
  const name = 'Broken partner ' + Date.now()
  await login(page)
  await addConnection(page, name, '/wrong')
  await rowOf(page, name).getByRole('link', { name: 'Mapping' }).click()
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(page.getByText('Saved', { exact: true })).toBeVisible()
  await page.getByRole('link', { name: 'Dashboard' }).click()
  await rowOf(page, name).getByRole('button', { name: 'Sync now' }).click()
  await expect(page.getByText('404')).toBeVisible()
  const firstRun = page.url()

  // when
  await page.getByRole('button', { name: 'Try again' }).click()

  // then: a new sync has started
  await expect(page).not.toHaveURL(firstRun)
  await expect(page).toHaveURL(/runs/)

  await expect(page.getByText('404')).toBeVisible() // ended, so we may delete it
  await deleteConnection(page, name)
})
