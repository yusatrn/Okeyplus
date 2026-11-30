import React, { useState } from 'react';
import { AVATAR_OPTIONS } from '../types/game';

interface AuthModalProps {
  onLogin: (username: string, avatar: string) => Promise<void>;
}

export const AuthModal: React.FC<AuthModalProps> = ({ onLogin }) => {
  const [username, setUsername] = useState('');
  const [avatar, setAvatar] = useState('crown');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = username.trim();
    if (trimmed.length < 2) {
      setError('Kullanıcı adı en az 2 karakter olmalıdır.');
      return;
    }
    setLoading(true);
    setError('');
    try {
      await onLogin(trimmed, avatar);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Giriş başarısız.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="modal-backdrop">
      <div className="modal-card" style={{ maxWidth: 440 }}>
        <div className="modal-header">
          <div className="brand">
            <div className="brand-mark">101</div>
            <div>
              <h2>Okeyplus 101</h2>
              <div className="brand-sub">Klasik 101 Okey • Online &amp; Yapay Zekâ</div>
            </div>
          </div>
        </div>

        <form onSubmit={handleSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <div className="form-field">
            <label htmlFor="auth-username">Kullanıcı Adınız</label>
            <input
              id="auth-username"
              className="input"
              placeholder="Örn: UstaOyuncu"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              maxLength={24}
              autoFocus
            />
          </div>

          <div className="form-field">
            <label>Avatar Seçin</label>
            <div className="avatar-grid">
              {AVATAR_OPTIONS.map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  className={`avatar-option ${avatar === opt.id ? 'selected' : ''}`}
                  onClick={() => setAvatar(opt.id)}
                >
                  <span className="avatar-emoji">{opt.emoji}</span>
                  <span style={{ fontSize: '0.74rem' }}>{opt.label}</span>
                </button>
              ))}
            </div>
          </div>

          {error && (
            <div style={{ color: '#f26a75', fontSize: '0.85rem', fontWeight: 600 }}>{error}</div>
          )}

          <button id="auth-submit-btn" type="submit" className="btn btn-primary" disabled={loading}>
            {loading ? 'Giriş yapılıyor...' : 'Masalara Giriş Yap (5.000 Çip Hediye)'}
          </button>
        </form>
      </div>
    </div>
  );
};
