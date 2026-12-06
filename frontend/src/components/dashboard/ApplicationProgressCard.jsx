import React from 'react';
import {
  Bar,
  BarChart,
  Cell,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { CheckCircle2, Clock, Sparkles, XCircle } from 'lucide-react';
import { Card } from '../ui/Card';
import Badge from '../ui/Badge';
import Button from '../ui/Button';
import Alert from '../ui/Alert';
import EmptyState from '../ui/EmptyState';
import Skeleton from '../ui/Skeleton';

const STATUS_ROWS = [
  {
    key: 'pending',
    statusKey: 'PENDING',
    label: 'Pending',
    variant: 'warning',
    color: '#D97706',
    Icon: Clock,
  },
  {
    key: 'shortlisted',
    statusKey: 'SHORTLISTED',
    label: 'Shortlisted',
    variant: 'information',
    color: '#2563EB',
    Icon: Sparkles,
  },
  {
    key: 'selected',
    statusKey: 'SELECTED',
    label: 'Selected',
    variant: 'success',
    color: '#16A34A',
    Icon: CheckCircle2,
  },
  {
    key: 'rejected',
    statusKey: 'REJECTED',
    label: 'Rejected',
    variant: 'danger',
    color: '#DC2626',
    Icon: XCircle,
  },
];

const ApplicationProgressCard = ({
  metrics,
  loading = false,
  error = '',
  onRetry,
  onBrowseJobs,
  onSelectStatus,
}) => {
  const safeMetrics = metrics ?? {
    total: 0,
    pending: 0,
    shortlisted: 0,
    selected: 0,
    rejected: 0,
  };

  const chartData = STATUS_ROWS.map((row) => ({
    name: row.label,
    statusKey: row.statusKey,
    count: safeMetrics[row.key] ?? 0,
    color: row.color,
  }));

  return (
    <Card className="p-5 sm:p-6">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="text-base font-semibold text-[#0F172A]">Application Progress</h2>
          <p className="mt-1 text-xs text-[#64748B]">
            Breakdown across current placement application stages.
          </p>
        </div>
        {!loading && !error ? (
          <Badge variant="neutral">{safeMetrics.total} Total</Badge>
        ) : null}
      </div>

      {loading ? (
        <div className="mt-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          {[1, 2, 3, 4].map((idx) => (
            <Skeleton key={idx} className="h-20 w-full" />
          ))}
        </div>
      ) : error ? (
        <div className="mt-4 space-y-3">
          <Alert variant="danger">{error}</Alert>
          {onRetry ? (
            <Button variant="outline" size="sm" onClick={onRetry}>
              Retry
            </Button>
          ) : null}
        </div>
      ) : safeMetrics.total === 0 ? (
        <div className="mt-4">
          <EmptyState
            title="No applications yet"
            description="Once you apply to open roles, your stage breakdown will appear here."
            actionLabel={onBrowseJobs ? 'Explore Jobs' : undefined}
            onAction={onBrowseJobs}
            className="py-8"
          />
        </div>
      ) : (
        <div className="mt-5 space-y-5">
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            {STATUS_ROWS.map(({ key, statusKey, label, variant, Icon }) => {
              const count = safeMetrics[key] ?? 0;
              const tileInner = (
                <>
                  <div className="flex items-center justify-between gap-2">
                    <Badge variant={variant}>
                      <Icon className="h-3 w-3" aria-hidden="true" />
                      <span>{label}</span>
                    </Badge>
                  </div>
                  <p className="mt-2.5 text-2xl font-bold tracking-tight text-[#0F172A]">
                    {count}
                  </p>
                </>
              );

              if (onSelectStatus) {
                return (
                  <button
                    key={key}
                    type="button"
                    onClick={() => onSelectStatus(statusKey)}
                    aria-label={`View ${label} applications (${count})`}
                    className="w-full cursor-pointer rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3.5 text-left transition-all duration-150 hover:border-slate-300 hover:bg-white hover:shadow-xs focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#2563EB]"
                  >
                    {tileInner}
                  </button>
                );
              }

              return (
                <div
                  key={key}
                  className="rounded-[10px] border border-[#E2E8F0] bg-[#F8FAFC] p-3.5"
                >
                  {tileInner}
                </div>
              );
            })}
          </div>

          <div className="min-w-0 rounded-[10px] border border-[#E2E8F0] bg-white p-3.5">
            <p className="mb-2 text-xs font-medium text-[#64748B]">Stage Distribution</p>
            <div className="w-full min-w-0">
              <ResponsiveContainer width="100%" height={176}>
                <BarChart
                  data={chartData}
                  layout="vertical"
                  margin={{ top: 4, right: 16, left: 8, bottom: 4 }}
                >
                  <XAxis
                    type="number"
                    allowDecimals={false}
                    tick={{ fill: '#64748B', fontSize: 12 }}
                    axisLine={{ stroke: '#E2E8F0' }}
                    tickLine={false}
                  />
                  <YAxis
                    type="category"
                    dataKey="name"
                    width={82}
                    tick={{ fill: '#0F172A', fontSize: 12 }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip
                    cursor={{ fill: '#F8FAFC' }}
                    contentStyle={{
                      backgroundColor: '#FFFFFF',
                      borderColor: '#E2E8F0',
                      borderRadius: '10px',
                      fontSize: '12px',
                      color: '#0F172A',
                    }}
                  />
                  <Bar
                    dataKey="count"
                    radius={[0, 6, 6, 0]}
                    barSize={18}
                    cursor={onSelectStatus ? 'pointer' : 'default'}
                    onClick={(entry) => {
                      const statusKey = entry?.statusKey ?? entry?.payload?.statusKey;
                      if (statusKey && onSelectStatus) {
                        onSelectStatus(statusKey);
                      }
                    }}
                  >
                    {chartData.map((entry) => (
                      <Cell
                        key={entry.name}
                        fill={entry.color}
                        cursor={onSelectStatus ? 'pointer' : 'default'}
                      />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>
        </div>
      )}
    </Card>
  );
};

export default React.memo(ApplicationProgressCard);
