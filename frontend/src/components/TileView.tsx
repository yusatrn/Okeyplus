import React from 'react';
import type { Tile, TileColor } from '../types/game';
import { isOkeyTile } from '../types/game';

interface TileViewProps {
  tile: Tile;
  okeyColor: TileColor;
  okeyNumber: number;
  size?: 'normal' | 'sm';
  selected?: boolean;
  staged?: boolean;
  justDrawn?: boolean;
  dragging?: boolean;
  interactive?: boolean;
  onClick?: () => void;
  onPointerDown?: (e: React.PointerEvent) => void;
}

export const TileView: React.FC<TileViewProps> = ({
  tile,
  okeyColor,
  okeyNumber,
  size = 'normal',
  selected = false,
  staged = false,
  justDrawn = false,
  dragging = false,
  interactive = false,
  onClick,
  onPointerDown,
}) => {
  const okey = isOkeyTile(tile, okeyColor, okeyNumber);
  const colorClass = tile.fakeJoker ? 'tile-color-FAKE' : `tile-color-${tile.color ?? 'BLACK'}`;

  return (
    <div
      className={[
        'okey-tile',
        size === 'sm' ? 'tile-sm' : '',
        selected ? 'selected' : '',
        staged ? 'staged' : '',
        justDrawn ? 'just-drawn' : '',
        dragging ? 'is-dragging' : '',
        okey ? 'is-okey' : '',
      ]
        .filter(Boolean)
        .join(' ')}
      style={interactive ? { touchAction: 'none' } : undefined}
      onClick={onClick}
      onPointerDown={onPointerDown}
      onDragStart={(e) => e.preventDefault()}
      title={
        tile.fakeJoker
          ? `Sahte Okey (${okeyNumber})`
          : okey
            ? `OKEY (${tile.number})`
            : `${tile.color} ${tile.number}`
      }
    >
      <span className={`tile-number ${colorClass}`}>
        {tile.fakeJoker ? '★' : tile.number}
      </span>
      <span className="tile-dimple" />
    </div>
  );
};
