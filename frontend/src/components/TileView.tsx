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
  draggable?: boolean;
  onClick?: () => void;
  onDragStart?: (e: React.DragEvent) => void;
  onDragOver?: (e: React.DragEvent) => void;
  onDrop?: (e: React.DragEvent) => void;
}

export const TileView: React.FC<TileViewProps> = ({
  tile,
  okeyColor,
  okeyNumber,
  size = 'normal',
  selected = false,
  staged = false,
  justDrawn = false,
  draggable = false,
  onClick,
  onDragStart,
  onDragOver,
  onDrop,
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
        okey ? 'is-okey' : '',
      ]
        .filter(Boolean)
        .join(' ')}
      draggable={draggable}
      onClick={onClick}
      onDragStart={onDragStart}
      onDragOver={onDragOver}
      onDrop={onDrop}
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
