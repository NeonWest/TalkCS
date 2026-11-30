import { useEffect, useRef } from 'react';
import { Client } from '@stomp/stompjs';
import { createSocket } from '../api/api';

export function useCommentUpdates(
    postId: string | undefined,
    token: string | null,
    onRefresh: () => void
) {
    const onRefreshRef = useRef(onRefresh);
    useEffect(() => { onRefreshRef.current = onRefresh; });

    useEffect(() => {
        if (!postId || !token) return;
        const client = new Client({
            webSocketFactory: createSocket,
            connectHeaders: { Authorization: `Bearer ${token}` },
            reconnectDelay: 5000,
            onConnect: () => {
                client.subscribe(`/topic/post/${postId}`, () => {
                    onRefreshRef.current();
                });
            },
        });
        client.activate();
        return () => { client.deactivate(); };
    }, [postId, token]);
}
