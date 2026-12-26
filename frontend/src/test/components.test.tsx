import { afterEach, describe, expect, it, vi } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { RideCard } from '@/components/RideCard'
import { ReportModal } from '@/components/ReportModal'
import Register from '@/pages/auth/Register'
import type { RideSummary } from '@/lib/types'
import { jsonResponse, renderWithProviders } from './utils'

afterEach(() => vi.restoreAllMocks())

const ride: RideSummary = {
  id: 'r1',
  host: { id: 'h1', fullName: 'Diya Krishnan', verificationLevel: 'INSTITUTION_VERIFIED', rating: 4.8, ratingCount: 5, ridesCompleted: 6, reliability: 0.95 },
  origin: { name: 'SRM IST Main Gate', location: { lat: 12.82, lng: 80.04 } },
  destination: { name: 'Chennai Central', location: { lat: 13.08, lng: 80.27 } },
  departureTime: '2026-12-20T12:40:00Z',
  flexibilityMinutes: 15,
  totalSeats: 3,
  seatsAvailable: 2,
  vehicleType: 'CAB',
  estimatedFare: 900,
  womenOnly: true,
  status: 'OPEN',
  routeDistanceKm: 45.2,
  routeDurationMin: 70,
  routeSource: 'ROAD_NETWORK',
}

describe('RideCard', () => {
  it('shows route, host, seats, fare and women-only badge', () => {
    renderWithProviders(<RideCard ride={ride} />)
    expect(screen.getByText('SRM IST Main Gate')).toBeInTheDocument()
    expect(screen.getByText('Chennai Central')).toBeInTheDocument()
    expect(screen.getByText('Diya Krishnan')).toBeInTheDocument()
    expect(screen.getByText('₹900')).toBeInTheDocument()
    expect(screen.getByText(/2\/3 seats/)).toBeInTheDocument()
    expect(screen.getByText('Women only')).toBeInTheDocument()
    expect(screen.getByRole('link')).toHaveAttribute('href', '/rides/r1')
  })
})

describe('Register page', () => {
  it('blocks non-SRM emails before calling the API', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch')
    renderWithProviders(<Register />, '/register')
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Full name'), 'Out Sider')
    await user.type(screen.getByLabelText('SRM email'), 'someone@gmail.com')
    await user.type(screen.getByLabelText('Department'), 'CSE')
    await user.selectOptions(screen.getByLabelText('Year'), '2')
    await user.type(screen.getByLabelText('Password'), 'Secret123')
    await user.type(screen.getByLabelText('Confirm password'), 'Secret123')
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByText(/Use your SRM email/)).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('shows the server message when the email is taken', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(jsonResponse({ code: 'EMAIL_TAKEN', message: 'taken' }, 409))
    renderWithProviders(<Register />, '/register')
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Full name'), 'Asha Rao')
    await user.type(screen.getByLabelText('SRM email'), 'asha@srmist.edu.in')
    await user.type(screen.getByLabelText('Department'), 'CSE')
    await user.selectOptions(screen.getByLabelText('Year'), '2')
    await user.type(screen.getByLabelText('Password'), 'Secret123')
    await user.type(screen.getByLabelText('Confirm password'), 'Secret123')
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByText(/already exists/)).toBeInTheDocument()
  })
})

describe('ReportModal', () => {
  it('requires enough detail, then posts the report and block', async () => {
    const calls: string[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      calls.push(`${init?.method} ${String(input)}`)
      return new Response(null, { status: init?.method === 'POST' && String(input).includes('/reports') ? 201 : 204 })
    })
    const onClose = vi.fn()
    renderWithProviders(<ReportModal userId="u9" userName="Rohan Iyer" rideId="r1" onClose={onClose} />)
    const user = userEvent.setup()
    const submit = screen.getByRole('button', { name: 'Submit' })
    expect(submit).toBeDisabled()
    await user.type(screen.getByLabelText('Details'), 'short')
    expect(submit).toBeDisabled()
    await user.type(screen.getByLabelText('Details'), ' but now long enough')
    await user.click(screen.getByRole('switch'))
    await user.click(submit)
    await waitFor(() => expect(onClose).toHaveBeenCalled())
    expect(calls).toEqual(['POST /api/v1/reports', 'POST /api/v1/blocks/u9'])
  })
})
