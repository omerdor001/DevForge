import { expect, type Page, test } from '@playwright/test'

/**
 * The MVP path through the real stack: register → skip onboarding → discover → save → roadmap →
 * check off a task. AI answers come from WireMock (e2e/wiremock), everything else is real.
 */

const IDEA = 'Home Energy Tracker' // rank 1 in e2e/wiremock/__files/discovery.json
const PASSWORD = 'e2e-correct-horse-battery'

function uniqueEmail() {
  return `e2e-${Date.now()}-${Math.random().toString(36).slice(2, 8)}@example.com`
}

async function register(page: Page, email: string) {
  await page.goto('/register')
  await page.getByLabel('Name').fill('Smoke Tester')
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password', { exact: true }).fill(PASSWORD)
  await page.getByLabel('Confirm password').fill(PASSWORD)
  await page.getByRole('button', { name: 'Create account' }).click()
}

function ideaCard(page: Page, title: string) {
  return page
    .locator('[data-slot="card"]')
    .filter({ has: page.getByRole('heading', { name: title }) })
}

test('register, discover an idea, save it, plan it and make progress', async ({ page }) => {
  const email = uniqueEmail()

  await test.step('register and skip onboarding', async () => {
    await register(page, email)
    await expect(page).toHaveURL(/\/onboarding$/)
    await page.getByRole('button', { name: 'Skip for now' }).click()
    await expect(page).toHaveURL(/\/dashboard$/)
    // New accounts are unverified until the emailed link is opened.
    await expect(page.getByRole('region', { name: 'Email verification' })).toContainText(email)
  })

  await test.step('discover ideas', async () => {
    await page.goto('/discover')
    await page
      .getByLabel('Describe what you want to build, learn, or explore.')
      .fill('A practical backend project with background jobs')
    await page.getByRole('button', { name: 'Search' }).click()
    await expect(page.getByRole('heading', { name: IDEA })).toBeVisible({ timeout: 30_000 })
    await expect(page.getByRole('heading', { name: 'Flaky Test Detective' })).toBeVisible()
  })

  await test.step('save the idea and find it under Saved Ideas', async () => {
    await ideaCard(page, IDEA)
      .getByRole('button', { name: `Save ${IDEA}` })
      .click()
    await expect(
      ideaCard(page, IDEA).getByRole('button', { name: `Remove ${IDEA} from saved ideas` }),
    ).toBeVisible()

    await page.getByRole('link', { name: 'Saved Ideas' }).first().click()
    await expect(page.getByRole('heading', { name: IDEA })).toBeVisible()
  })

  await test.step('generate a roadmap', async () => {
    await page.getByRole('heading', { name: IDEA }).getByRole('link', { name: IDEA }).click()
    await page.getByRole('link', { name: 'Create roadmap' }).click()
    await expect(page.getByRole('heading', { name: 'Plan this project' })).toBeVisible()
    await page.getByRole('button', { name: 'Generate roadmap' }).click()
    await expect(page.getByRole('heading', { name: 'Planning' })).toBeVisible({ timeout: 30_000 })
  })

  await test.step('check off a task and keep the progress after a reload', async () => {
    await page.getByRole('checkbox', { name: 'Mark Write user stories as done' }).click()
    await expect(
      page.getByRole('checkbox', { name: 'Mark Write user stories as not done' }),
    ).toBeChecked()
    await expect(page.getByRole('region', { name: 'Planning' })).toContainText('1/2 done')

    await page.reload()
    await expect(
      page.getByRole('checkbox', { name: 'Mark Write user stories as not done' }),
    ).toBeChecked()
  })
})

test('signed-out visitors are sent to sign in, and bad credentials are rejected', async ({
  page,
}) => {
  await page.goto('/saved')
  await expect(page).toHaveURL(/\/login$/)

  await page.getByLabel('Email').fill(uniqueEmail())
  await page.getByLabel('Password').fill('not-the-password')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('alert')).toContainText('Invalid email or password')
})
