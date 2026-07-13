import { expect, test } from '@playwright/test'

test('production build does not create a demo token when the API is unavailable', async ({ page }) => {
  await page.goto('/profile')
  await expect(page).toHaveURL(/\/login/)
  const token = await page.evaluate(() => localStorage.getItem('hmdp-token'))
  expect(token).not.toBe('mock-demo-token')
})
