import { AlertCircle, CheckCircle2, Info, AlertTriangle } from 'lucide-react';

const styles = {
  information: {
    container: 'border-blue-200 bg-[#EFF6FF] text-[#172554]',
    iconColor: 'text-[#2563EB]',
    Icon: Info,
  },
  info: {
    container: 'border-blue-200 bg-[#EFF6FF] text-[#172554]',
    iconColor: 'text-[#2563EB]',
    Icon: Info,
  },
  success: {
    container: 'border-green-200 bg-green-50 text-green-900',
    iconColor: 'text-[#16A34A]',
    Icon: CheckCircle2,
  },
  warning: {
    container: 'border-amber-200 bg-amber-50 text-amber-900',
    iconColor: 'text-[#D97706]',
    Icon: AlertTriangle,
  },
  danger: {
    container: 'border-red-200 bg-red-50 text-red-900',
    iconColor: 'text-[#DC2626]',
    Icon: AlertCircle,
  },
  neutral: {
    container: 'border-[#E2E8F0] bg-[#F8FAFC] text-[#0F172A]',
    iconColor: 'text-[#64748B]',
    Icon: Info,
  },
};

const Alert = ({ variant = 'information', title, children, action, className = '' }) => {
  const cfg = styles[variant] || styles.information;
  const { Icon } = cfg;
  const role = variant === 'danger' || variant === 'warning' ? 'alert' : 'status';

  return (
    <div
      role={role}
      className={`flex items-start gap-3 rounded-[10px] border px-4 py-3 text-sm ${cfg.container} ${className}`}
    >
      <Icon className={`mt-0.5 h-4 w-4 shrink-0 ${cfg.iconColor}`} aria-hidden="true" />
      <div className="min-w-0 flex-1">
        {title ? <p className="font-semibold">{title}</p> : null}
        {children ? <div className={title ? 'mt-0.5 opacity-90' : ''}>{children}</div> : null}
      </div>
      {action ? <div className="shrink-0">{action}</div> : null}
    </div>
  );
};

export default Alert;
