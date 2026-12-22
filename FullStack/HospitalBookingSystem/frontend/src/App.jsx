import React, { useEffect, useState, useCallback, useRef } from 'react'
import LiveTerminal from './components/LiveTerminal.jsx'

const fmt = (n) => Number(n || 0).toLocaleString('en-US')

const FILTER_OPTIONS = [
  { value: 'ALL', label: 'All results' },
  { value: 'SUCCESS', label: 'Successful' },
  { value: 'FAILED', label: 'Failed' },
]

const PAGE_SIZE_OPTIONS = [
  { value: 50, label: '50 / page' },
  { value: 100, label: '100 / page' },
  { value: 200, label: '200 / page' },
]

function FilterDropdown({ value, onChange, options = FILTER_OPTIONS, minWidth = 158 }) {
  const [open, setOpen] = useState(false)
  const containerRef = useRef(null)

  useEffect(() => {
    const handleOutside = (e) => {
      if (containerRef.current && !containerRef.current.contains(e.target)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', handleOutside)
    return () => document.removeEventListener('mousedown', handleOutside)
  }, [])

  const selected = options.find((o) => o.value === value) || options[0]

  return (
    <div className="custom-select" style={{ minWidth }} ref={containerRef}>
      <button
        type="button"
        className={`custom-select-trigger${open ? ' open' : ''}`}
        aria-haspopup="listbox"
        aria-expanded={open}
        onClick={() => setOpen((o) => !o)}
      >
        <span>{selected.label}</span>
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="m6 9 6 6 6-6" />
        </svg>
      </button>
      {open && (
        <div className="custom-select-menu" role="listbox">
          {options.map((opt) => (
            <button
              key={opt.value}
              type="button"
              role="option"
              aria-selected={opt.value === value}
              className={`custom-select-option${opt.value === value ? ' selected' : ''}`}
              onClick={() => {
                onChange(opt.value)
                setOpen(false)
              }}
            >
              <span>{opt.label}</span>
            </button>
          ))}
        </div>
      )}
    </div>
  )
}

function Icon({ type }) {
  if (type === 'processed') {
    return (
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
        <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
        <circle cx="9" cy="7" r="4" />
        <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
        <path d="M16 3.13a4 4 0 0 1 0 7.75" />
      </svg>
    )
  }
  if (type === 'success') {
    return (
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
        <circle cx="12" cy="12" r="10" />
        <path d="m9 12 2 2 4-4" />
      </svg>
    )
  }
  if (type === 'failed') {
    return (
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
        <circle cx="12" cy="12" r="10" />
        <path d="m15 9-6 6" />
        <path d="m9 9 6 6" />
      </svg>
    )
  }
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
      <path d="M22 12h-4l-3 9L9 3l-3 9H2" />
    </svg>
  )
}

export default function App() {
  const [patientCountInput, setPatientCountInput] = useState('10000')
  const [showDetails, setShowDetails] = useState(true)
  const [viewMode, setViewMode] = useState('board')
  const [filter, setFilter] = useState('ALL')
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const [pageSize, setPageSize] = useState(50)
  const [uiError, setUiError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [terminalOpen, setTerminalOpen] = useState(false)

  const [resultsData, setResultsData] = useState({
    runId: 0,
    totalMatching: 0,
    totalCompleted: 0,
    results: [],
  })
  const [resultsLoading, setResultsLoading] = useState(false)
  const [resultsError, setResultsError] = useState('')

  const [data, setData] = useState({
    status: 'idle',
    runId: 0,
    patientCount: 0,
    showDetails: true,
    processed: 0,
    successful: 0,
    failed: 0,
    pending: 0,
    successRate: 0,
    elapsedSeconds: 0,
    throughputPerSec: 0,
    error: '',
    retentionNote: 'Retains all records for the latest simulation run only (~1 MB per 250k patients).',
    throughputHistory: [],
    recentSuccess: [],
    recentFailed: [],
  })

  const fetchStatus = useCallback(async () => {
    try {
      const res = await fetch('/api/bookings/status')
      if (!res.ok) {
        throw new Error(`Status request failed (${res.status})`)
      }
      const json = await res.json()
      setData(json)
      if (json.status === 'error' && json.error) {
        setUiError(json.error)
      }
    } catch (err) {
      setUiError(`Backend connection error: ${err.message}`)
    }
  }, [])

  const fetchResultsPage = useCallback(async (runIdOverride) => {
    const activeRunId = runIdOverride != null ? runIdOverride : data.runId
    if (!activeRunId) {
      setResultsData({ runId: 0, totalMatching: 0, totalCompleted: 0, results: [] })
      return
    }
    setResultsLoading(true)
    setResultsError('')
    try {
      const params = new URLSearchParams({
        runId: String(activeRunId),
        page: String(page),
        size: String(pageSize),
        status: filter,
        search,
      })
      const res = await fetch(`/api/bookings/results?${params.toString()}`)
      const json = await res.json().catch(() => ({}))
      if (!res.ok) {
        throw new Error(json.error || `Failed to load results (${res.status})`)
      }
      setResultsData(json)
    } catch (err) {
      setResultsError(err.message)
    } finally {
      setResultsLoading(false)
    }
  }, [data.runId, page, pageSize, filter, search])

  useEffect(() => {
    fetchStatus()
  }, [fetchStatus])

  useEffect(() => {
    if (viewMode === 'list') {
      fetchResultsPage()
    }
  }, [viewMode, fetchResultsPage, data.status, data.processed])

  useEffect(() => {
    const intervalMs = data.status === 'running' ? 400 : 2000
    const timer = setInterval(() => {
      fetchStatus()
    }, intervalMs)
    return () => clearInterval(timer)
  }, [data.status, fetchStatus])

  const handleRun = async (e) => {
    e?.preventDefault()
    setUiError('')
    const count = parseInt(patientCountInput, 10)
    if (Number.isNaN(count) || count < 1 || count > 500000) {
      setUiError('Please enter a patient count between 1 and 500,000.')
      return
    }
    setSubmitting(true)
    setPage(0)
    try {
      const res = await fetch('/api/bookings/run', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ patientCount: count, showDetails }),
      })
      const body = await res.json().catch(() => ({}))
      if (!res.ok) {
        setUiError(body.error || `Could not start simulation (${res.status})`)
      } else {
        await fetchStatus()
      }
    } catch (err) {
      setUiError(`Failed to reach Java backend: ${err.message}`)
    } finally {
      setSubmitting(false)
    }
  }

  const isRunning = data.status === 'running'
  const progressPct = data.patientCount > 0 ? Math.min(100, (data.processed * 100) / data.patientCount) : 0
  const maxBar = Math.max(1, ...(data.throughputHistory || []))
  const bars = Array.from({ length: 20 }, (_, i) => {
    const arr = data.throughputHistory || []
    const offset = Math.max(0, arr.length - 20)
    return arr[offset + i] || 0
  })

  const statusLabel =
    data.status === 'running'
      ? '● Running'
      : data.status === 'completed'
      ? 'Completed'
      : data.status === 'error'
      ? 'Error'
      : ''

  return (
    <div className={`app-shell${terminalOpen ? ' terminal-open' : ''}`}>
      <main>
      <header>
        <div className="row">
          <img style={{ width: 195, marginRight: 10 }} src="/northbridge.svg" alt="Northbridge Regional Health Trust" />
          <div>
            <h1>Booking overview</h1>
            <p>Java 21 virtual-thread appointment simulation</p>
          </div>
        </div>
        <div className="row" style={{ gap: 14 }}>
          <button
            type="button"
            role="switch"
            aria-checked={terminalOpen}
            className={`terminal-toggle${terminalOpen ? ' on' : ''}`}
            onClick={() => setTerminalOpen((o) => !o)}
          >
            <span>Live terminal</span>
            <span className="toggle-track" aria-hidden="true">
              <span className="toggle-knob" />
            </span>
          </button>
          {statusLabel && <span className={`status-pill ${data.status}`}>{statusLabel}</span>}
        </div>
      </header>

      <section style={{ marginTop: 22 }}>
        <div className="row">
          <h2>Run booking simulation</h2>
          <div className="row">
            {[10, 10000, 100000, 250000].map((preset) => (
              <button
                key={preset}
                type="button"
                className="preset-btn"
                disabled={isRunning}
                onClick={() => setPatientCountInput(String(preset))}
              >
                {fmt(preset)}
              </button>
            ))}
          </div>
        </div>
        <form className="controls-bar" onSubmit={handleRun}>
          <label>
            Patient count
            <input
              type="number"
              min="1"
              max="500000"
              value={patientCountInput}
              onChange={(e) => setPatientCountInput(e.target.value)}
              disabled={isRunning}
              style={{ width: 180 }}
              required
            />
          </label>
          <label className="checkbox-label">
            <input
              type="checkbox"
              checked={showDetails}
              onChange={(e) => setShowDetails(e.target.checked)}
              disabled={isRunning}
            />
            Display individual results (bounded sample)
          </label>
          <button type="submit" className="primary" disabled={isRunning || submitting}>
            {isRunning ? 'Running…' : 'Run booking simulation'}
          </button>
        </form>
        {uiError && <div className="error-banner">{uiError}</div>}
      </section>

      <div className="grid stats-grid">
        <article>
          <div className="row">
            <span>Total processed</span>
            <Icon type="processed" />
          </div>
          <strong>{fmt(data.processed)}</strong>
          <small>of {fmt(data.patientCount)} patients</small>
        </article>
        <article>
          <div className="row">
            <span>Successful</span>
            <Icon type="success" />
          </div>
          <strong>{fmt(data.successful)}</strong>
          <small>Booking confirmed</small>
        </article>
        <article>
          <div className="row">
            <span>Failed</span>
            <Icon type="failed" />
          </div>
          <strong>{fmt(data.failed)}</strong>
          <small>Service errors</small>
        </article>
        <article>
          <div className="row">
            <span>Success rate</span>
            <Icon type="rate" />
          </div>
          <strong>{data.processed > 0 ? `${Number(data.successRate).toFixed(2)}%` : '—'}</strong>
          <small>Of processed requests</small>
        </article>
      </div>

      <div className="grid mid">
        <section>
          <div className="row">
            <h2>Booking throughput</h2>
            <small>{fmt(data.throughputPerSec)} / sec average</small>
          </div>
          <p>Completed requests per second (live from Java backend)</p>
          <div className="chart">
            {bars.map((val, idx) => (
              <i key={idx} title={`${fmt(val)} / sec`} style={{ height: `${Math.min(100, (val * 100) / maxBar)}%` }} />
            ))}
          </div>
          <p className="row">
            <span>Execution time</span>
            <span>{Number(data.elapsedSeconds).toFixed(2)} s</span>
          </p>
        </section>

        <section>
          <div className="row">
            <h2>Run progress</h2>
            <small>{statusLabel}</small>
          </div>
          <div className="gauge">
            <div
              className="gauge-arc"
              style={{
                background: `conic-gradient(from 270deg, #107659 ${progressPct * 1.8}deg, #e1eee6 0)`,
              }}
            />
            <b className="gauge-percent">{progressPct.toFixed(1)}%</b>
          </div>
          <div className="details">
            <b>{fmt(data.pending)} remaining</b>
            <p>Total execution time · {Number(data.elapsedSeconds).toFixed(2)} s</p>
          </div>
        </section>
      </div>

      <section>
        <div className="row">
          <div>
            <h2>Booking activity</h2>
            <small>
              {data.retentionNote || 'Retains all records for the latest simulation run only (~1 MB per 250k patients).'}
            </small>
          </div>
          <div className="row">
            <button
              type="button"
              className={viewMode === 'board' ? 'primary' : ''}
              onClick={() => setViewMode('board')}
            >
              Board
            </button>
            <button
              type="button"
              className={viewMode === 'list' ? 'primary' : ''}
              onClick={() => setViewMode('list')}
            >
              List
            </button>
          </div>
        </div>

        {viewMode === 'board' ? (
          <div className="board">
            <div className="lane">
              <b>Pending · {fmt(data.pending)}</b>
              {data.pending > 0 ? (
                <div className="ticket">
                  <span className="badge">…</span>
                  <div>
                    {fmt(data.pending)} patients queued
                    <small>Processed by virtual threads in Java</small>
                  </div>
                </div>
              ) : (
                <div className="ticket">
                  <span className="badge">✓</span>
                  <div>
                    No pending patients
                    <small>Queue clear</small>
                  </div>
                </div>
              )}
            </div>

            <div className="lane">
              <b>Successful · {fmt(data.successful)}</b>
              {(data.recentSuccess || []).map((r) => (
                <div key={r.patientId} className="ticket">
                  <span className="badge">✓</span>
                  <div>
                    {r.formattedId}
                    <small>{r.durationMs} ms · {r.message}</small>
                  </div>
                </div>
              ))}
            </div>

            <div className="lane">
              <b>Failed · {fmt(data.failed)}</b>
              {(data.recentFailed || []).map((r) => (
                <div key={r.patientId} className="ticket">
                  <span className="badge">×</span>
                  <div>
                    {r.formattedId}
                    <small>{r.message}</small>
                  </div>
                </div>
              ))}
            </div>
          </div>
        ) : (
          <>
            <div className="filter-row">
              <input
                className="filter-input"
                placeholder="Find patient ID, e.g. 142"
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value)
                  setPage(0)
                }}
                style={{ width: 220 }}
              />
              <FilterDropdown
                value={filter}
                options={FILTER_OPTIONS}
                onChange={(val) => {
                  setFilter(val)
                  setPage(0)
                }}
              />
              <FilterDropdown
                value={pageSize}
                options={PAGE_SIZE_OPTIONS}
                minWidth={136}
                onChange={(val) => {
                  setPageSize(val)
                  setPage(0)
                }}
              />
            </div>
            {resultsError && <div className="error-banner">{resultsError}</div>}
            <div className="list">
              <table>
                <thead>
                  <tr>
                    <th>Patient ID</th>
                    <th>Booking Status</th>
                    <th>Failure / Message</th>
                    <th>Duration</th>
                  </tr>
                </thead>
                <tbody>
                  {resultsLoading && (resultsData.results || []).length === 0 ? (
                    <tr>
                      <td colSpan="4">Loading booking results…</td>
                    </tr>
                  ) : (resultsData.results || []).length === 0 ? (
                    <tr>
                      <td colSpan="4">No matching booking records found.</td>
                    </tr>
                  ) : (
                    resultsData.results.map((r) => (
                      <tr key={r.patientId}>
                        <td>{r.formattedId}</td>
                        <td>
                          <span className={`result-badge ${r.success ? 'success' : 'failed'}`}>
                            {r.success ? 'Successful' : 'Failed'}
                          </span>
                        </td>
                        <td>{r.success ? '—' : r.message}</td>
                        <td>{r.durationMs} ms</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
            <div className="pagination-bar">
              <button
                type="button"
                disabled={page <= 0 || resultsLoading}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                Previous
              </button>
              <small>
                {resultsData.totalMatching > 0
                  ? `Showing ${fmt(page * pageSize + 1)}–${fmt(Math.min((page + 1) * pageSize, resultsData.totalMatching))} of ${fmt(resultsData.totalMatching)}`
                  : 'Showing 0 of 0'}
                {` · Page ${page + 1}`}
              </small>
              <button
                type="button"
                disabled={(page + 1) * pageSize >= (resultsData.totalMatching || 0) || resultsLoading}
                onClick={() => setPage((p) => p + 1)}
              >
                Next
              </button>
            </div>
          </>
        )}
      </section>
      </main>
      <LiveTerminal open={terminalOpen} onClose={() => setTerminalOpen(false)} />
    </div>
  )
}
