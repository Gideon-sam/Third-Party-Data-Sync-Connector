const { test, expect } = require('@playwright/test')
const { login } = require('./steps')

test('wrong password shows an error', async ({ page }) => {
  // given
  await page.goto('/login')
  await page.getByLabel('Username').fill('admin')
  await page.getByRole('textbox', { name: 'Password' }).fill('wrong-password')

  // when
  await page.getByRole('button', { name: 'Login' }).click()

  // then
  await expect(page.getByRole('alert')).toBeVisible()
  await expect(page).toHaveURL('/login')
})

test('logout goes back to the login page', async ({ page }) => {
  // given
  await login(page)

  // when
  await page.getByRole('button', { name: 'Logout' }).click()

  // then
  await expect(page).toHaveURL('/login')
})
