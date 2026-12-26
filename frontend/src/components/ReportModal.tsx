import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api, errorMessage } from '@/lib/api'
import type { ReportCategory } from '@/lib/types'
import { Button, Modal, Notice, SelectInput, TextArea, Toggle } from './ui'
import { useToast } from './Toast'

export const reportCategories: Record<ReportCategory, string> = {
  HARASSMENT: 'Harassment',
  INAPPROPRIATE_BEHAVIOUR: 'Inappropriate behaviour',
  MISLEADING_DETAILS: 'Misleading ride details',
  UNSAFE_DRIVING: 'Unsafe driving',
  SUSPICIOUS_ACTIVITY: 'Suspicious activity',
  OTHER: 'Something else',
}

export function ReportModal({ userId, userName, rideId, onClose }: { userId: string; userName: string; rideId?: string; onClose: () => void }) {
  const toast = useToast()
  const qc = useQueryClient()
  const [category, setCategory] = useState<ReportCategory>('INAPPROPRIATE_BEHAVIOUR')
  const [description, setDescription] = useState('')
  const [alsoBlock, setAlsoBlock] = useState(false)
  const mut = useMutation({
    mutationFn: async () => {
      if (description.trim().length > 0) {
        await api('/reports', { body: { reportedUserId: userId, rideId, category, description: description.trim() } })
      }
      if (alsoBlock) await api(`/blocks/${userId}`, { method: 'POST' })
    },
    onSuccess: () => {
      toast(alsoBlock ? `${userName} is blocked${description.trim() ? ' and your report was sent' : ''}.` : 'Report sent. Our moderators will review it.')
      qc.invalidateQueries({ queryKey: ['blocks'] })
      qc.invalidateQueries({ queryKey: ['reports', 'mine'] })
      onClose()
    },
  })
  const tooShort = description.trim().length > 0 && description.trim().length < 10
  const nothing = description.trim().length === 0 && !alsoBlock
  return (
    <Modal
      open
      onClose={onClose}
      title={`Report or block ${userName}`}
      footer={
        <>
          <Button variant="ghost" onClick={onClose}>Cancel</Button>
          <Button variant="danger" loading={mut.isPending} disabled={tooShort || nothing} onClick={() => mut.mutate()}>Submit</Button>
        </>
      }
    >
      <div className="space-y-4">
        <Notice tone="warn">If you’re in immediate danger, call 112 (India emergency services) first.</Notice>
        <SelectInput label="What happened?" value={category} onChange={(e) => setCategory(e.target.value as ReportCategory)}>
          {Object.entries(reportCategories).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </SelectInput>
        <TextArea
          label="Details"
          rows={4}
          maxLength={2000}
          error={tooShort ? 'Add a little more detail (10+ characters)' : undefined}
          hint="Reports are confidential. The person isn’t told who reported them."
          value={description}
          onChange={(e) => setDescription(e.target.value)}
        />
        <Toggle label={`Block ${userName.split(' ')[0]}`} description="You won’t see each other’s rides, and they can’t request yours." checked={alsoBlock} onChange={setAlsoBlock} />
        {mut.isError && <Notice tone="danger">{errorMessage(mut.error)}</Notice>}
      </div>
    </Modal>
  )
}
