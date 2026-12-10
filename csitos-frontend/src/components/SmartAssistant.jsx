import { useEffect, useMemo, useRef, useState } from 'react'
import { Bot, LoaderCircle, Send, Sparkles, Trash2, X } from 'lucide-react'
import { api, errorMessage } from '../services/api'
import { useAuth } from '../context/AuthContext'

export default function SmartAssistant() {
  const { user } = useAuth()
  const storageKey = useMemo(
    () => (user ? `csitos_assistant_${user.role}_${user.id || user.email}` : null),
    [user]
  )

  const [open, setOpen] = useState(false)
  const [input, setInput] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [suggestions, setSuggestions] = useState([])
  const [messages, setMessages] = useState([])
  const listEndRef = useRef(null)

  useEffect(() => {
    if (!storageKey) return
    try {
      const saved = JSON.parse(sessionStorage.getItem(storageKey) || '[]')
      if (Array.isArray(saved) && saved.length > 0) {
        setMessages(saved)
      } else {
        setMessages([
          {
            id: 'welcome',
            role: 'assistant',
            text: `Hi ${user?.fullName || 'there'}! Ask me about your ${user?.role?.toLowerCase()} CSITOS records (read-only).`,
          },
        ])
      }
    } catch {
      setMessages([])
    }
  }, [storageKey, user?.fullName, user?.role])

  useEffect(() => {
    if (!storageKey || messages.length === 0) return
    try {
      sessionStorage.setItem(storageKey, JSON.stringify(messages.slice(-20)))
    } catch {
      // Ignore storage quota errors
    }
  }, [storageKey, messages])

  useEffect(() => {
    if (!open || !user) return
    api
      .get('/api/assistant/suggestions')
      .then((res) => setSuggestions(Array.isArray(res.data) ? res.data : []))
      .catch(() => {})
  }, [open, user])

  useEffect(() => {
    listEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages, loading, open])

  if (!user) return null

  async function sendQuestion(textToSend) {
    const text = (textToSend ?? input).trim()
    if (!text || loading) return

    const userMsg = { id: `u_${Date.now()}`, role: 'user', text }
    const nextHistory = [...messages, userMsg]
    setMessages(nextHistory)
    if (textToSend === undefined) setInput('')
    setError('')
    setLoading(true)

    try {
      const historyPayload = messages
        .filter((m) => m.id !== 'welcome')
        .slice(-12)
        .map((m) => ({ role: m.role, content: m.text }))

      const { data } = await api.post('/api/assistant/chat', {
        message: text,
        history: historyPayload,
      })

      setMessages((prev) => [
        ...prev,
        {
          id: `a_${Date.now()}`,
          role: 'assistant',
          text: data.reply,
          mode: data.mode,
          sources: data.sources,
        },
      ])
      if (Array.isArray(data.suggestions) && data.suggestions.length > 0) {
        setSuggestions(data.suggestions)
      }
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setLoading(false)
    }
  }

  function clearHistory() {
    const initial = [
      {
        id: 'welcome',
        role: 'assistant',
        text: `Hi ${user?.fullName || 'there'}! Ask me about your ${user?.role?.toLowerCase()} CSITOS records (read-only).`,
      },
    ]
    setMessages(initial)
    setError('')
    if (storageKey) sessionStorage.removeItem(storageKey)
  }

  return (
    <>
      {open && (
        <section
          aria-label="CSITOS Smart Assistant"
          className="fixed bottom-20 right-4 z-50 flex h-[520px] max-h-[80vh] w-[calc(100vw-2rem)] flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-2xl sm:right-6 sm:w-[400px]"
        >
          <header className="flex items-center justify-between bg-[#17233d] px-4 py-3 text-white">
            <div className="flex items-center gap-2.5">
              <span className="grid h-8 w-8 place-items-center rounded-lg bg-blue-500">
                <Bot size={18} />
              </span>
              <div>
                <div className="text-sm font-bold leading-tight">CSITOS Smart Assistant</div>
                <div className="text-[11px] text-slate-300">{user.role} · Live DB Grounded</div>
              </div>
            </div>
            <div className="flex items-center gap-1">
              <button
                type="button"
                aria-label="Clear chat history"
                onClick={clearHistory}
                className="rounded-lg p-1.5 text-slate-300 hover:bg-white/10 hover:text-white"
              >
                <Trash2 size={15} />
              </button>
              <button
                type="button"
                aria-label="Close Smart Assistant"
                onClick={() => setOpen(false)}
                className="rounded-lg p-1.5 text-slate-300 hover:bg-white/10 hover:text-white"
              >
                <X size={17} />
              </button>
            </div>
          </header>

          <div className="flex-1 space-y-3 overflow-y-auto bg-[#f5f7fb] p-4">
            {messages.map((m) => (
              <div
                key={m.id}
                className={`flex ${m.role === 'user' ? 'justify-end' : 'justify-start'}`}
              >
                <div
                  className={`max-w-[85%] whitespace-pre-line rounded-2xl px-3.5 py-2.5 text-sm leading-relaxed ${
                    m.role === 'user'
                      ? 'bg-[#3858d6] text-white'
                      : 'border border-slate-200 bg-white text-ink shadow-sm'
                  }`}
                >
                  {m.text}
                </div>
              </div>
            ))}

            {loading && (
              <div className="flex justify-start">
                <div className="inline-flex items-center gap-2 rounded-2xl border border-slate-200 bg-white px-3.5 py-2 text-xs muted shadow-sm">
                  <LoaderCircle size={14} className="animate-spin text-brand" />
                  Querying CSITOS records…
                </div>
              </div>
            )}

            {error && (
              <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-3 text-xs text-red-800">
                {error}
              </div>
            )}

            <div ref={listEndRef} />
          </div>

          {suggestions.length > 0 && (
            <div className="flex gap-1.5 overflow-x-auto border-t border-slate-100 bg-white px-3 py-2">
              {suggestions.map((s) => (
                <button
                  key={s}
                  type="button"
                  disabled={loading}
                  onClick={() => sendQuestion(s)}
                  className="shrink-0 rounded-full border border-slate-200 bg-slate-50 px-2.5 py-1 text-xs font-medium text-slate-700 hover:border-indigo-300 hover:bg-indigo-50"
                >
                  {s}
                </button>
              ))}
            </div>
          )}

          <form
            onSubmit={(e) => {
              e.preventDefault()
              sendQuestion()
            }}
            className="flex items-center gap-2 border-t border-slate-200 bg-white p-3"
          >
            <input
              type="text"
              className="field !py-2 text-sm"
              placeholder="Ask about timetable, labs, subjects…"
              maxLength={1000}
              value={input}
              onChange={(e) => setInput(e.target.value)}
            />
            <button
              type="submit"
              aria-label="Send message"
              disabled={loading || !input.trim()}
              className="btn btn-primary !px-3 !py-2"
            >
              <Send size={16} />
            </button>
          </form>
        </section>
      )}

      <button
        type="button"
        aria-label="Smart Assistant"
        onClick={() => setOpen((v) => !v)}
        className="fixed bottom-5 right-4 z-40 inline-flex items-center gap-2 rounded-full bg-[#17233d] px-4 py-3 text-sm font-semibold text-white shadow-xl transition hover:bg-[#273756] sm:right-6"
      >
        <Sparkles size={17} className="text-blue-300" />
        <span>Smart Assistant</span>
      </button>
    </>
  )
}
