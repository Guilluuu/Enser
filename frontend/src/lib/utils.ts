import { type ClassValue, clsx } from 'clsx';
import { twMerge } from 'tailwind-merge';
import { Tier } from '../types';

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

export function getTierColor(tier: Tier): string {
  switch (tier) {
    case 'BRONZE':
      return '#855331';
    case 'SILVER':
      return '#64748b';
    case 'GOLD':
      return '#d97706';
    case 'DIAMOND':
      return '#0284c7';
    default:
      return '#71717a';
  }
}

export function getTierBadgeClasses(tier: Tier): string {
  switch (tier) {
    case 'BRONZE':
      return 'bg-amber-950/5 text-[#855331] border-[#855331]/20 font-medium';
    case 'SILVER':
      return 'bg-slate-500/10 text-slate-700 border-slate-300 font-medium';
    case 'GOLD':
      return 'bg-amber-500/10 text-amber-800 border-amber-300 font-medium';
    case 'DIAMOND':
      return 'bg-sky-500/10 text-sky-800 border-sky-300 font-medium';
  }
}
