import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { useState } from "react";
import { RegisterForm } from "./RegisterForm";
import { Eye, EyeOff, LockKeyhole, Mail, Monitor, ShieldCheck } from "lucide-react";

import { Brand } from "@/components/Brand";
import { ThemeButton, type Theme } from "@/components/ThemeButton";

type Props = {
  error: string;
  busy: boolean;
  login: (email: string, password: string) => void;
  theme: Theme;
  toggleTheme: () => void;
};

export function LoginForm({ error, busy, login, theme, toggleTheme }: Props) {
  const [registering, setRegistering] = useState(false);
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);

  return (
    <div className="login">
      <div className="login-hero">
        <Brand />
        <div>
          <h1>
            Your menu.
            <br />
            Every display.
            <br />
            <em>One place.</em>
          </h1>
          <p>
            Manage product data, publish changes and track every update across your store's
            electronic displays.
          </p>
          <div className="login-stats">
            <div>
              <Monitor size={21} />
              <span>Digital displays</span>
            </div>
            <div>
              <ShieldCheck size={21} />
              <span>Auditable activity</span>
            </div>
          </div>
        </div>
        <small>Product display management</small>
      </div>
      <div className="login-body">
        <ThemeButton theme={theme} toggle={toggleTheme} className="login-theme" />
        <div className="login-box">
          {registering ? (
            <RegisterForm back={() => setRegistering(false)} />
          ) : (
            <>
              <h2>Sign in to GrappleESL</h2>
              <p>Enter your account credentials to access your workspace.</p>
              {error && (
                <div className="error" role="alert">
                  {error}
                </div>
              )}
              <form
                className="login-form"
                onSubmit={(event) => {
                  event.preventDefault();
                  if (!busy) login(email, password);
                }}
              >
                <label htmlFor="login-email">Email address</label>
                <div className="login-input">
                  <Mail size={18} />
                  <Input
                    id="login-email"
                    type="email"
                    autoComplete="username"
                    required
                    maxLength={254}
                    placeholder="name@example.com"
                    value={email}
                    onChange={(event) => setEmail(event.target.value)}
                  />
                </div>
                <label htmlFor="login-password">Password</label>
                <div className="login-input">
                  <LockKeyhole size={18} />
                  <Input
                    id="login-password"
                    type={showPassword ? "text" : "password"}
                    autoComplete="current-password"
                    required
                    maxLength={1024}
                    placeholder="Enter your password"
                    value={password}
                    onChange={(event) => setPassword(event.target.value)}
                  />
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="iconbtn password-toggle"
                    aria-label={showPassword ? "Hide password" : "Show password"}
                    onClick={() => setShowPassword((value) => !value)}
                  >
                    {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                  </Button>
                </div>
                <Button type="submit" className="primary wide login-submit" disabled={busy}>
                  {busy ? "Signing in..." : "Sign in"}
                </Button>
              </form>
              <Button
                type="button"
                variant="outline"
                className="secondary wide mt-4"
                onClick={() => setRegistering(true)}
              >
                Register your company
              </Button>
              <div className="login-foot">
                <ShieldCheck size={17} /> Private workspace · Secure sign-in.
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
