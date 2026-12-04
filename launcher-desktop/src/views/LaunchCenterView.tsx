import LaunchCenterPanel, { type RuntimeState } from '../ui/LaunchCenterPanel';

type Props = {
  runtime: RuntimeState; busy: boolean; onVerify: () => void; onRepair: () => void;
  onCancel: () => void; onExport: () => void; onOpenLogs: () => void; onAction: (action: string) => void;
  notice?: string;
};

export default function LaunchCenterView(props: Props) {
  return <div className="flex h-full min-h-0 flex-col pb-6 pr-6"><LaunchCenterPanel {...props} /></div>;
}
