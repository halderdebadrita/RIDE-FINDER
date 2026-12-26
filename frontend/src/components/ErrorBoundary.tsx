import { Component, type ErrorInfo, type ReactNode } from 'react'

/** Last-resort boundary so a rendering bug shows a recoverable message instead of a blank page. */
export class ErrorBoundary extends Component<{ children: ReactNode }, { error: Error | null }> {
  state = { error: null as Error | null }

  static getDerivedStateFromError(error: Error) {
    return { error }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error('Unhandled UI error', error, info.componentStack)
  }

  render() {
    if (!this.state.error) return this.props.children
    return (
      <div className="flex min-h-dvh flex-col items-center justify-center gap-3 px-6 text-center">
        <h1 className="text-2xl font-semibold">Something went wrong</h1>
        <p className="max-w-sm text-[15px] text-ink-500">This screen hit an unexpected error. Your data is safe. Reload to continue.</p>
        <button className="rounded-xl bg-ink-900 px-5 py-3 font-semibold text-paper" onClick={() => window.location.reload()}>
          Reload
        </button>
      </div>
    )
  }
}
