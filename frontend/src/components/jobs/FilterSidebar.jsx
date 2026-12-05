import React from 'react';
import { SlidersHorizontal } from 'lucide-react';
import Button from '../ui/Button';
import { Card } from '../ui/Card';
import Input from '../ui/Input';
import Select from '../ui/Select';

/**
 * FilterSidebar
 * Light SaaS filter panel supporting all backend-supported JobSpecification criteria.
 */
const FilterSidebar = ({
  filters,
  onFilterChange,
  onApplyFilters,
  onResetFilters,
  loading = false,
  companies,
}) => {
  const safeFilters = filters ?? {};

  const employmentType = safeFilters.employmentType ?? '';
  const workMode = safeFilters.workMode ?? '';
  const salaryMin = safeFilters.salaryMin ?? '';
  const salaryMax = safeFilters.salaryMax ?? '';
  const requiredSkills = safeFilters.requiredSkills ?? '';
  const companyId = safeFilters.companyId ?? '';

  const handleChange = (key, value) => {
    onFilterChange?.(key, value);
  };

  return (
    <Card className="p-5" aria-label="Job filters">
      <div className="flex items-center justify-between gap-3 border-b border-[#E2E8F0] pb-4">
        <div className="flex items-center gap-2">
          <SlidersHorizontal className="h-4 w-4 text-[#2563EB]" aria-hidden="true" />
          <h2 className="text-base font-semibold text-[#0F172A]">Filters</h2>
        </div>
        <span className="text-xs text-[#64748B]">Refine results</span>
      </div>

      <div className="mt-4 space-y-4">
        <Select
          id="employmentType"
          label="Employment Type"
          value={employmentType}
          onChange={(e) => handleChange('employmentType', e?.target?.value ?? '')}
          aria-label="Employment type"
          disabled={loading}
          className="min-h-[42px]"
        >
          <option value="">Any</option>
          <option value="FULL_TIME">Full Time</option>
          <option value="PART_TIME">Part Time</option>
          <option value="INTERNSHIP">Internship</option>
          <option value="CONTRACT">Contract</option>
        </Select>

        <Select
          id="workMode"
          label="Work Mode"
          value={workMode}
          onChange={(e) => handleChange('workMode', e?.target?.value ?? '')}
          aria-label="Work mode"
          disabled={loading}
          className="min-h-[42px]"
        >
          <option value="">Any</option>
          <option value="REMOTE">Remote</option>
          <option value="HYBRID">Hybrid</option>
          <option value="ONSITE">Onsite</option>
        </Select>

        <div>
          <span className="mb-1.5 block text-sm font-medium text-[#0F172A]">
            Annual Salary (INR)
          </span>
          <div className="grid grid-cols-2 gap-2">
            <Input
              id="salaryMin"
              type="number"
              inputMode="numeric"
              value={salaryMin}
              onChange={(e) => handleChange('salaryMin', e?.target?.value ?? '')}
              placeholder="Min"
              aria-label="Minimum salary"
              disabled={loading}
              min={0}
            />
            <Input
              id="salaryMax"
              type="number"
              inputMode="numeric"
              value={salaryMax}
              onChange={(e) => handleChange('salaryMax', e?.target?.value ?? '')}
              placeholder="Max"
              aria-label="Maximum salary"
              disabled={loading}
              min={0}
            />
          </div>
        </div>

        <Input
          id="requiredSkills"
          type="text"
          label="Required Skills"
          value={requiredSkills}
          onChange={(e) => handleChange('requiredSkills', e?.target?.value ?? '')}
          placeholder="e.g. React, Spring Boot"
          aria-label="Required skills"
          disabled={loading}
        />

        <Select
          id="companyId"
          label="Company"
          value={companyId}
          onChange={(e) => handleChange('companyId', e?.target?.value ?? '')}
          aria-label="Company"
          disabled={loading}
          className="min-h-[42px]"
        >
          <option value="">All Companies</option>
          {(companies ?? []).map((c) => (
            <option key={c?.id} value={c?.id ?? ''}>
              {c?.name ?? 'Company'}
            </option>
          ))}
        </Select>
      </div>

      <div className="mt-5 flex gap-2 border-t border-[#E2E8F0] pt-4">
        <Button
          type="button"
          variant="primary"
          size="sm"
          onClick={() => onApplyFilters?.()}
          disabled={loading}
          className="min-h-[40px] flex-1"
        >
          Apply Filters
        </Button>

        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() => onResetFilters?.()}
          disabled={loading}
          className="min-h-[40px]"
        >
          Reset
        </Button>
      </div>
    </Card>
  );
};

export default React.memo(FilterSidebar);
