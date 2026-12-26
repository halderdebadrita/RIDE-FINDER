import { describe, expect, it } from 'vitest'
import { registerSchema, rideSchema } from '@/lib/schemas'
import { istNowParts } from '@/lib/format'

const base = { fullName: 'Asha Rao', email: 'asha@srmist.edu.in', password: 'Secret123', confirm: 'Secret123', department: 'CSE', yearOfStudy: '2' }

describe('registerSchema', () => {
  it('accepts an SRM email', () => {
    expect(registerSchema.safeParse(base).success).toBe(true)
  })
  it('rejects non-SRM and look-alike domains', () => {
    for (const email of ['asha@gmail.com', 'asha@fake-srmist.edu.in', 'asha@srmist.edu.in.evil.com']) {
      const r = registerSchema.safeParse({ ...base, email })
      expect(r.success, email).toBe(false)
    }
  })
  it('requires a letter and a digit and matching confirmation', () => {
    expect(registerSchema.safeParse({ ...base, password: 'abcdefgh', confirm: 'abcdefgh' }).success).toBe(false)
    expect(registerSchema.safeParse({ ...base, confirm: 'Other1234' }).success).toBe(false)
  })
})

describe('rideSchema', () => {
  const place = { name: 'SRM', location: { lat: 12.82, lng: 80.04 } }
  const later = istNowParts(180)
  const ride = { origin: place, destination: place, date: later.date, time: later.time, flexibilityMinutes: '15', totalSeats: '3', vehicleType: 'CAB', estimatedFare: '900', womenOnly: false, luggageAllowed: true, noSmoking: true }
  it('accepts a valid ride', () => {
    expect(rideSchema.safeParse(ride).success).toBe(true)
  })
  it('rejects past departures, zero seats and negative fares', () => {
    const past = istNowParts(-60)
    expect(rideSchema.safeParse({ ...ride, date: past.date, time: past.time }).success).toBe(false)
    expect(rideSchema.safeParse({ ...ride, totalSeats: '0' }).success).toBe(false)
    expect(rideSchema.safeParse({ ...ride, estimatedFare: '-5' }).success).toBe(false)
    expect(rideSchema.safeParse({ ...ride, origin: null }).success).toBe(false)
  })
})
