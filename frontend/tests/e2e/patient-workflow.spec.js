import { expect, test } from '@playwright/test';

test('patient can register and reach doctors and queue tracking', async ({ page }) => {
  const suffix = `${Date.now()}${Math.floor(Math.random() * 1000)}`;
  await page.goto('/register');
  await page.getByLabel('Full name').fill('Browser Test Patient');
  await page.getByLabel('Email').fill(`browser-${suffix}@queueless.local`);
  await page.getByLabel('Contact number').fill('9800000999');
  await page.getByLabel('Password').fill('Patient@123');
  await page.getByRole('button', { name: 'Register' }).click();

  await expect(page).toHaveURL(/\/patient$/);
  await expect(page.getByRole('heading', { name: /Welcome,/ })).toBeVisible();

  await page.getByRole('link', { name: 'All Doctors' }).click();
  await expect(page).toHaveURL(/\/doctors$/);
  await expect(page.getByRole('heading', { name: 'Doctors', exact: true })).toBeVisible();

  await page.goto('/queue/my-status');
  await expect(page).toHaveURL(/\/queue\/my-status$/);
});
